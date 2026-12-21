package fit.iuh.innovation.service.form.impl;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.dto.response.form.DocumentGenerateResponse;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.repository.form.*;
import fit.iuh.innovation.service.form.FormAttachmentService;
import fit.iuh.innovation.service.form.MarkerDocumentService;
import fit.iuh.innovation.service.form.marker.ComputedFields;
import fit.iuh.innovation.service.form.marker.TemplateEngines;
import fit.iuh.innovation.service.form.marker.TemplateSourceResolver;
import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.shared.exception.*;
import fit.iuh.shared.service.storage.FileStorageService;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;
import tools.jackson.databind.ObjectMapper;

/**
 * Cài đặt {@link MarkerDocumentService}: tính ô tự tính, kiểm tra giá trị, điền DOCX qua {@code
 * SdtFillService} và lưu file vào kho lưu trữ.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MarkerDocumentServiceImpl implements MarkerDocumentService {
    private final TemplateVersionRepository versions;
    private final GeneratedDocumentRepository documents;
    private final FileStorageService storage;
    private final StorageProperties properties;
    private final ObjectMapper mapper;
    private final fit.iuh.innovation.service.form.SdtFillService sdtFill;
    private final FormAttachmentService attachments;
    private TemplateSourceResolver sourceResolver;

    @org.springframework.beans.factory.annotation.Autowired
    @Override
    public void setSourceResolver(TemplateSourceResolver resolver) {
        this.sourceResolver = resolver;
    }

    @Transactional(readOnly = true)
    @Override
    public SavedInput readInput(String templateId, String documentId) {
        var document =
                documents
                        .findById(documentId)
                        .filter(d -> d.getFormTemplate().getId().equals(templateId))
                        .orElseThrow(() -> new AppException(ErrorCode.DOCUMENT_NOT_FOUND));
        var actor = SecurityContextHolder.getContext().getAuthentication();
        boolean administrator =
                actor.getAuthorities().stream()
                        .anyMatch(
                                a ->
                                        Set.of("ROLE_QUAN_TRI_VIEN_QLKH_HTQT")
                                                .contains(a.getAuthority()));
        if (!administrator && !actor.getName().equals(document.getGeneratedBy()))
            throw new AppException(ErrorCode.UNAUTHORIZED);
        return savedInputOf(document);
    }

    /** Người gọi phải kiểm tra quyền truy cập văn bản này trong chính transaction đọc. */
    @Override
    public SavedInput savedInputOf(GeneratedDocument document) {
        if (document.getTemplateVersion() == null || document.getInputValuesJson() == null)
            throw new MarkerTemplateValidationException(
                    "Tài liệu này chưa có dữ liệu đã nhập được lưu.");
        TemplateEngines.requireV3(document.getTemplateVersion());
        Map<String, Object> values =
                mapper.readValue(
                        document.getInputValuesJson(),
                        new tools.jackson.core.type.TypeReference<Map<String, Object>>() {});
        var resolved =
                sourceResolver != null
                                && sourceResolver.dynamic(
                                        sourceResolver.fields(document.getTemplateVersion()))
                        ? sourceResolver.resolve(
                                document.getTemplateVersion(), values, contextOf(document))
                        : null;
        return new SavedInput(
                document.getTemplateVersion().getFormTemplate().getId(),
                fit.iuh.innovation.dto.response.form.TemplateVersionInfo.from(
                        document.getTemplateVersion()),
                resolved == null ? values : resolved.values(),
                resolved == null ? contextOf(document) : resolved.context(),
                resolved == null ? List.of() : resolved.warnings());
    }

    private record Rendered(
            fit.iuh.innovation.entity.TemplateVersion version,
            byte[] output,
            Map<String, Object> values,
            fit.iuh.innovation.dto.request.form.SourceContext context) {}

    /** Điền biểu mẫu đã biên dịch của một phiên bản; không lưu gì. */
    private Rendered render(
            String templateId,
            String versionId,
            Map<String, Object> values,
            String missingPolicy,
            fit.iuh.innovation.dto.request.form.SourceContext context,
            boolean strict) {
        return render(templateId, versionId, values, missingPolicy, context, strict, true);
    }

    /**
     * compiled.docx của một phiên bản (không đổi sau khi lưu) — giữ trong RAM để không tải lại /
     * tính hash cho mỗi lần điền.
     */
    private static final int COMPILED_CACHE_SIZE = 20;

    private final Map<String, byte[]> compiledCache =
            java.util.Collections.synchronizedMap(
                    new java.util.LinkedHashMap<>(32, 0.75f, true) {
                        @Override
                        protected boolean removeEldestEntry(Map.Entry<String, byte[]> e) {
                            return size() > COMPILED_CACHE_SIZE;
                        }
                    });

    private byte[] compiled(fit.iuh.innovation.entity.TemplateVersion version) {
        byte[] hit = compiledCache.get(version.getId());
        if (hit != null) return hit;
        byte[] compiled;
        try (var in = storage.loadAsResource(version.getCompiledFilePath()).getInputStream()) {
            compiled = in.readAllBytes();
        } catch (IOException e) {
            throw new AppException(ErrorCode.TEMPLATE_FILE_UPLOAD_FAILED);
        }
        if (!sha(compiled).equals(version.getCompiledSha256()))
            throw new MarkerTemplateValidationException(
                    "File biên dịch không khớp hash của phiên bản đã lưu.");
        compiledCache.put(version.getId(), compiled);
        return compiled;
    }

    /**
     * resolveSources=false: giá trị đã chốt sẵn (bộ hồ sơ đã nộp) — không lấy lại "Dữ liệu hệ
     * thống" theo dữ liệu hiện tại.
     */
    private Rendered render(
            String templateId,
            String versionId,
            Map<String, Object> values,
            String missingPolicy,
            fit.iuh.innovation.dto.request.form.SourceContext context,
            boolean strict,
            boolean resolveSources) {
        if (versionId == null || versionId.isBlank())
            throw new MarkerTemplateValidationException(
                    "Cần chọn phiên bản template để tạo tài liệu.");
        if (missingPolicy != null && !Set.of("blank", "error").contains(missingPolicy))
            throw new MarkerTemplateValidationException(
                    "Chính sách dữ liệu thiếu phải là blank hoặc error.");
        var version =
                versions.findById(versionId)
                        .filter(v -> v.getFormTemplate().getId().equals(templateId))
                        .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_VERSION_NOT_FOUND));
        TemplateEngines.requireV3(version);
        byte[] compiled = compiled(version);
        var fields =
                Arrays.asList(
                        mapper.readValue(version.getFieldsV2Json(), MarkerFieldSchema[].class));
        var resolved =
                !resolveSources || sourceResolver == null || !sourceResolver.dynamic(fields)
                        ? null
                        : sourceResolver.resolve(version, values, context);
        if (resolved != null) {
            if (strict
                    && resolved.warnings().stream()
                            .anyMatch(TemplateSourceResolver.Issue::required))
                throw new MarkerTemplateValidationException(
                        resolved.warnings().stream()
                                .filter(TemplateSourceResolver.Issue::required)
                                .map(w -> w.path() + ": " + w.message())
                                .toList());
            values = resolved.values();
            context = resolved.context();
        }
        var computed =
                ComputedFields.apply(
                        fields, values); // tổng điểm / mức đã chọn: luôn tính lại ở server
        if (strict && !computed.issues().isEmpty())
            throw new MarkerTemplateValidationException(computed.issues());
        values = computed.values();
        // bản nháp (strict=false) lưu được khi còn ô bắt buộc trống;
        // nộp hồ sơ kiểm lại đủ ô bằng requireComplete
        byte[] output =
                sdtFill.fill(
                        compiled,
                        fields,
                        attachments.resolve(fields, values),
                        "error".equals(missingPolicy),
                        true,
                        strict);
        return new Rendered(version, output, values, context);
    }

    /**
     * Điền từ giá trị đã chốt (bộ hồ sơ đã nộp): không lấy lại dữ liệu nguồn, trường tính toán vẫn
     * tính lại như lúc chốt.
     */
    @Transactional(readOnly = true)
    @Override
    public byte[] previewFrozen(String templateId, String versionId, Map<String, Object> values) {
        return render(templateId, versionId, values, "blank", null, false, false).output();
    }

    /** "Xem trước": văn bản đã điền như khi tạo chính thức, nhưng không lưu văn bản nào. */
    @Transactional(readOnly = true)
    @Override
    public byte[] preview(String templateId, String versionId, Map<String, Object> values) {
        return render(templateId, versionId, values, "blank", null, false).output();
    }

    @Transactional
    @Override
    public GeneratedDocument generate(
            String templateId,
            String versionId,
            Map<String, Object> values,
            String missingPolicy,
            Innovation innovation) {
        return generate(
                templateId,
                versionId,
                values,
                missingPolicy,
                innovation,
                innovation == null
                        ? null
                        : new fit.iuh.innovation.dto.request.form.SourceContext(
                                innovation.getId(), null, null, null));
    }

    @Transactional
    @Override
    public GeneratedDocument generate(
            String templateId,
            String versionId,
            Map<String, Object> values,
            String missingPolicy,
            Innovation innovation,
            fit.iuh.innovation.dto.request.form.SourceContext context) {
        return generate(templateId, versionId, values, missingPolicy, innovation, context, true);
    }

    /**
     * strict=false: bản nháp — bỏ qua lỗi ô tính toán / nguồn dữ liệu bắt buộc, vẫn lưu giá trị và
     * file.
     */
    @Transactional
    @Override
    public GeneratedDocument generate(
            String templateId,
            String versionId,
            Map<String, Object> values,
            String missingPolicy,
            Innovation innovation,
            fit.iuh.innovation.dto.request.form.SourceContext context,
            boolean strict) {
        var rendered = render(templateId, versionId, values, missingPolicy, context, strict);
        var version = rendered.version();
        byte[] output = rendered.output();
        String key = properties.getGeneratedDir() + "/marker/" + UUID.randomUUID() + "/output.docx";
        boolean synchronizedTransaction =
                TransactionSynchronizationManager.isSynchronizationActive();
        if (synchronizedTransaction)
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCompletion(int status) {
                            if (status != STATUS_COMMITTED) cleanup(key);
                        }
                    });
        try {
            storage.store(new ByteArrayInputStream(output), "", key);
            var generated =
                    GeneratedDocument.builder()
                            .formTemplate(version.getFormTemplate())
                            .templateVersion(version)
                            .innovation(innovation)
                            .sourceContextJson(
                                    rendered.context() == null
                                            ? null
                                            : mapper.writeValueAsString(rendered.context()))
                            .inputValuesJson(
                                    mapper.writeValueAsString(
                                            rendered.values() == null
                                                    ? Map.of()
                                                    : rendered.values()))
                            .generatedBy(
                                    SecurityContextHolder.getContext()
                                            .getAuthentication()
                                            .getName())
                            .docxFilePath(key)
                            .generatedFileName(
                                    version.getFormTemplate()
                                                    .getName()
                                                    .replaceAll("[\\r\\n/\\\\]", "_")
                                            + ".docx")
                            .build();
            return documents.saveAndFlush(generated);
        } catch (RuntimeException e) {
            if (!synchronizedTransaction) cleanup(key);
            throw e;
        }
    }

    @Transactional
    @Override
    public DocumentGenerateResponse generateForTest(
            String templateId, String versionId, Map<String, Object> values, String missingPolicy) {
        var generated = generate(templateId, versionId, values, missingPolicy, null);
        return DocumentGenerateResponse.builder()
                .generatedDocumentId(generated.getId())
                .templateVersionId(versionId)
                .docxPresignedUrl(storage.getPresignedUrl(generated.getDocxFilePath(), 15))
                .build();
    }

    @Transactional(readOnly = true)
    @Override
    public byte[] preview(
            String templateId,
            String versionId,
            Map<String, Object> values,
            fit.iuh.innovation.dto.request.form.SourceContext context) {
        return render(templateId, versionId, values, "blank", context, false).output();
    }

    /**
     * Giá trị đã lưu của tài liệu phải đủ ô bắt buộc và hợp lệ như lúc tạo chính thức (dùng khi nộp
     * hồ sơ); thiếu → MarkerTemplateValidationException.
     */
    @Transactional(readOnly = true)
    @Override
    public void requireComplete(GeneratedDocument document) {
        if (document.getTemplateVersion() == null || document.getInputValuesJson() == null)
            throw new MarkerTemplateValidationException("Chưa có dữ liệu đã nhập.");
        Map<String, Object> values =
                mapper.readValue(
                        document.getInputValuesJson(),
                        new tools.jackson.core.type.TypeReference<Map<String, Object>>() {});
        // như lúc tạo chính thức: ô bắt buộc phải có, ô không bắt buộc được để trống
        try {
            render(
                    document.getFormTemplate().getId(),
                    document.getTemplateVersion().getId(),
                    values,
                    "blank",
                    contextOf(document),
                    true);
        } catch (MarkerTemplateValidationException e) {
            var fields =
                    Arrays.asList(
                            mapper.readValue(
                                    document.getTemplateVersion().getFieldsV2Json(),
                                    MarkerFieldSchema[].class));
            throw new MarkerTemplateValidationException(
                    e.getIssues().stream().map(issue -> labelled(fields, issue)).toList());
        }
    }

    /**
     * "bang_2.1.ngay_sinh: bắt buộc nhập" → "Bảng 2 – dòng 2: Ngày tháng năm sinh: bắt buộc nhập"
     * (người nộp không biết mã biến).
     */
    static String labelled(List<MarkerFieldSchema> fields, String issue) {
        int colon = issue.indexOf(": ");
        if (colon < 0) return issue;
        String[] path = issue.substring(0, colon).split("\\.");
        var field = fields.stream().filter(f -> f.name().equals(path[0])).findFirst().orElse(null);
        if (field == null) return issue;
        String label =
                field.label() == null || field.label().isBlank() ? field.name() : field.label();
        if (path.length == 3 && field.columns() != null && path[1].matches("\\d+")) {
            var column =
                    field.columns().stream()
                            .filter(c -> c.name().equals(path[2]))
                            .findFirst()
                            .orElse(null);
            label +=
                    " – dòng "
                            + (Integer.parseInt(path[1]) + 1)
                            + ": "
                            + (column == null || column.label() == null ? path[2] : column.label());
        } else if (path.length != 1) return issue;
        return label + issue.substring(colon);
    }

    @Override
    public fit.iuh.innovation.dto.request.form.SourceContext contextOf(GeneratedDocument document) {
        if (document.getSourceContextJson() != null)
            return mapper.readValue(
                    document.getSourceContextJson(),
                    fit.iuh.innovation.dto.request.form.SourceContext.class);
        return document.getInnovation() == null
                ? null
                : new fit.iuh.innovation.dto.request.form.SourceContext(
                        document.getInnovation().getId(), null, null, null);
    }

    @Override
    public boolean dynamic(GeneratedDocument document) {
        return sourceResolver != null
                && document.getTemplateVersion() != null
                && sourceResolver.dynamic(sourceResolver.fields(document.getTemplateVersion()));
    }

    @Transactional(readOnly = true)
    @Override
    public org.springframework.core.io.Resource currentOutput(GeneratedDocument document) {
        if (!dynamic(document)) return storage.loadAsResource(document.getDocxFilePath());
        Map<String, Object> values =
                mapper.readValue(
                        document.getInputValuesJson(),
                        new tools.jackson.core.type.TypeReference<Map<String, Object>>() {});
        return new org.springframework.core.io.ByteArrayResource(
                render(
                                document.getFormTemplate().getId(),
                                document.getTemplateVersion().getId(),
                                values,
                                "blank",
                                contextOf(document),
                                true)
                        .output());
    }

    @Transactional(readOnly = true)
    @Override
    public TemplateSourceResolver.Resolved resolve(
            String templateId,
            String versionId,
            Map<String, Object> values,
            fit.iuh.innovation.dto.request.form.SourceContext context) {
        var version =
                versions.findById(versionId)
                        .filter(v -> v.getFormTemplate().getId().equals(templateId))
                        .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_VERSION_NOT_FOUND));
        TemplateEngines.requireV3(version);
        return sourceResolver.resolve(version, values, context);
    }

    @Transactional
    @Override
    public DocumentGenerateResponse generateForContext(
            String templateId,
            String versionId,
            Map<String, Object> values,
            String missingPolicy,
            fit.iuh.innovation.dto.request.form.SourceContext context) {
        var document = generate(templateId, versionId, values, missingPolicy, null, context);
        return DocumentGenerateResponse.builder()
                .generatedDocumentId(document.getId())
                .templateVersionId(versionId)
                .docxPresignedUrl("/api/documents/" + document.getId() + "/download")
                .build();
    }

    @Transactional
    @Override
    public void refill(GeneratedDocument document, Map<String, Object> extra) {
        if (document.getTemplateVersion() == null || document.getInputValuesJson() == null)
            throw new MarkerTemplateValidationException("Văn bản chưa có dữ liệu đã nhập.");
        Map<String, Object> values =
                new java.util.LinkedHashMap<>(
                        mapper.readValue(
                                document.getInputValuesJson(),
                                new tools.jackson.core.type.TypeReference<
                                        Map<String, Object>>() {}));
        if (extra != null) values.putAll(extra);
        var rendered =
                render(
                        document.getFormTemplate().getId(),
                        document.getTemplateVersion().getId(),
                        values,
                        "blank",
                        contextOf(document),
                        false,
                        false);
        String key = properties.getGeneratedDir() + "/marker/" + UUID.randomUUID() + "/output.docx";
        String old = document.getDocxFilePath();
        storage.store(new ByteArrayInputStream(rendered.output()), "", key);
        if (TransactionSynchronizationManager.isSynchronizationActive())
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCompletion(int status) {
                            if (status == STATUS_COMMITTED) {
                                if (old != null && !old.equals(key)) cleanup(old);
                            } else cleanup(key);
                        }
                    });
        document.setDocxFilePath(key);
        document.setInputValuesJson(
                mapper.writeValueAsString(
                        rendered.values() == null ? Map.of() : rendered.values()));
        documents.save(document);
    }

    private static String sha(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private void cleanup(String key) {
        try {
            storage.delete(key);
        } catch (RuntimeException e) {
            log.warn("Could not clean failed marker output {}", key, e);
        }
    }
}
