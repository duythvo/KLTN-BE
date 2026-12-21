package fit.iuh.innovation.service.form.impl;

import fit.iuh.innovation.dto.request.form.MarkerTemplateUploadRequest;
import fit.iuh.innovation.dto.response.form.MarkerTemplateUploadResponse;
import fit.iuh.innovation.dto.response.form.TemplateVersionInfo;
import fit.iuh.innovation.entity.FormTemplate;
import fit.iuh.innovation.entity.TemplateVersion;
import fit.iuh.innovation.entity.enums.TemplateStatus;
import fit.iuh.innovation.repository.form.FormTemplateRepository;
import fit.iuh.innovation.repository.form.TemplateVersionRepository;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.innovation.service.form.MarkerTemplateService;
import fit.iuh.innovation.service.form.marker.TemplateEngines;
import fit.iuh.innovation.service.form.marker.TemplateSourceResolver;
import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import fit.iuh.shared.service.storage.FileStorageService;
import fit.iuh.shared.util.ServerTiming;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.Resource;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.ObjectMapper;

/**
 * Cài đặt {@link MarkerTemplateService}. File được kiểm tra (đóng gói DOCX, schema khớp content
 * control) và nhận diện bằng SHA-256 trước khi lưu.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MarkerTemplateServiceImpl implements MarkerTemplateService {
    private final FormTemplateRepository templates;
    private TemplateSourceResolver sourceResolver;

    /** Gắn bộ lấy dữ liệu nguồn (inject qua setter để tránh vòng phụ thuộc). */
    @Autowired
    public void setSourceResolver(TemplateSourceResolver resolver) {
        this.sourceResolver = resolver;
    }

    private final TemplateVersionRepository versions;
    private final InnovationRoundRepository rounds;
    private final FileStorageService storage;
    private final StorageProperties storageProperties;
    private final ObjectMapper mapper;
    private final fit.iuh.innovation.service.form.sdt.SdtTemplateValidator sdtValidator;

    /**
     * Lưu phiên bản = ghi file trước (tải lên song song, không khóa gì), rồi một transaction ngắn
     * cho metadata. Transaction lỗi thì xóa các file nó định tham chiếu, nên không bản ghi nào trỏ
     * tới file không tồn tại. Unit test dựng service bằng tay: không có transaction manager → chạy
     * không transaction.
     */
    private TransactionOperations tx = TransactionOperations.withoutTransaction();

    @Autowired(required = false)
    void setTransactionManager(PlatformTransactionManager manager) {
        this.tx = new TransactionTemplate(manager);
    }

    /** Tạo biểu mẫu mới với phiên bản đầu tiên. */
    public MarkerTemplateUploadResponse create(
            MarkerTemplateUploadRequest request, MultipartFile original, MultipartFile compiled) {
        return save(null, request, original, compiled);
    }

    /** Thêm phiên bản mới cho biểu mẫu đã có. */
    public MarkerTemplateUploadResponse addVersion(
            String templateId,
            MarkerTemplateUploadRequest request,
            MultipartFile original,
            MultipartFile compiled) {
        return save(templateId, request, original, compiled);
    }

    /**
     * Sao chép phiên bản mới nhất (kiểm tra file nguồn khớp mã băm đã lưu) sang đợt đích hoặc thư
     * viện.
     */
    @Transactional
    public MarkerTemplateUploadResponse cloneTemplate(String sourceId, String targetRoundId) {
        var source =
                templates
                        .findById(sourceId)
                        .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_NOT_FOUND));
        var version =
                versions.findTopByFormTemplateIdOrderByVersionNumberDesc(sourceId)
                        .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_VERSION_NOT_FOUND));
        TemplateEngines.requireV3(version);
        try (var original = storage.loadAsResource(version.getOriginalFilePath()).getInputStream();
                var compiled =
                        storage.loadAsResource(version.getCompiledFilePath()).getInputStream()) {
            byte[] sourceBytes = original.readAllBytes(), compiledBytes = compiled.readAllBytes();
            if (!hash(sourceBytes).equals(version.getOriginalSha256())
                    || !hash(compiledBytes).equals(version.getCompiledSha256()))
                throw new MarkerTemplateValidationException(
                        "File nguồn không khớp phiên bản đã lưu.");
            String name = source.getName();
            if (targetRoundId == null || targetRoundId.isBlank() || targetRoundId.equals("library"))
                name = (name.length() > 244 ? name.substring(0, 244) : name) + " (Bản sao)";
            var request =
                    new MarkerTemplateUploadRequest(
                            name,
                            source.getDescription(),
                            targetRoundId,
                            source.getTemplateType(),
                            source.getTargetAudience(),
                            TemplateEngines.V3,
                            version.getSchemaVersion(),
                            Arrays.asList(
                                    mapper.readValue(
                                            version.getFieldsV2Json(),
                                            fit.iuh.innovation.dto.request.form.MarkerFieldSchema[]
                                                    .class)));
            return save(
                    null,
                    request,
                    bytesFile(source.getOriginalFileName(), sourceBytes),
                    bytesFile("compiled.docx", compiledBytes));
        } catch (IOException e) {
            throw new AppException(ErrorCode.TEMPLATE_FILE_UPLOAD_FAILED);
        }
    }

    private static MultipartFile bytesFile(String name, byte[] data) {
        return new MultipartFile() {
            public String getName() {
                return "file";
            }

            public String getOriginalFilename() {
                return name;
            }

            public String getContentType() {
                return "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
            }

            public boolean isEmpty() {
                return data.length == 0;
            }

            public long getSize() {
                return data.length;
            }

            public byte[] getBytes() {
                return data.clone();
            }

            public java.io.InputStream getInputStream() {
                return new ByteArrayInputStream(data);
            }

            public void transferTo(java.io.File target) throws IOException {
                java.nio.file.Files.write(target.toPath(), data);
            }
        };
    }

    private MarkerTemplateUploadResponse save(
            String templateId,
            MarkerTemplateUploadRequest request,
            MultipartFile original,
            MultipartFile compiled) {
        var timing = ServerTiming.start();
        if (request == null
                || !TemplateEngines.V3.equals(request.engineVersion())
                || !Integer.valueOf(2).equals(request.schemaVersion()))
            throw new MarkerTemplateValidationException(
                    "Yêu cầu engineVersion=v3/schemaVersion=2.");
        if (request.name() == null || request.name().isBlank() || request.name().length() > 255)
            throw new MarkerTemplateValidationException("Tên template phải có từ 1 đến 255 ký tự.");
        if (request.templateType() != null && request.templateType().length() > 255
                || request.targetAudience() != null && request.targetAudience().length() > 255)
            throw new MarkerTemplateValidationException("Loại mẫu hoặc đối tượng áp dụng quá dài.");
        // "Lưu" v3 của biểu mẫu đã có:
        // file gốc không đổi thì không gửi lại, nhận diện bằng mã băm
        boolean reuseOriginal = (original == null || original.isEmpty()) && templateId != null;
        if (reuseOriginal
                && (request.originalSha256() == null
                        || !request.originalSha256().matches("[0-9a-f]{64}")))
            throw new MarkerTemplateValidationException("Thiếu file gốc của biểu mẫu.");
        byte[] originalBytes = reuseOriginal ? null : read(original);
        byte[] compiledBytes =
                fit.iuh.innovation.service.form.sdt.OoxmlRepair.repair(read(compiled));
        timing.mark("read");
        var fields = sdtValidator.validate(originalBytes, compiledBytes, request.fields());
        if (sourceResolver != null)
            sourceResolver.validateConfiguration(templateId, fields, request.innovationRoundId());
        String fieldsJson = mapper.valueToTree(fields).toString();
        String originalHash = reuseOriginal ? request.originalSha256() : hash(originalBytes),
                compiledHash = hash(compiledBytes);
        timing.mark("validate");
        String user = SecurityContextHolder.getContext().getAuthentication().getName();

        precheck(templateId, reuseOriginal ? originalHash : null);
        timing.mark("precheck");

        String directory =
                storageProperties.getTemplatesDir()
                        + "/marker/"
                        + (templateId == null ? "new" : templateId)
                        + "/"
                        + UUID.randomUUID();
        String newOriginalKey = reuseOriginal ? null : directory + "/original.docx";
        String compiledKey = directory + "/compiled.docx";
        List<String> newKeys =
                reuseOriginal ? List.of(compiledKey) : List.of(newOriginalKey, compiledKey);
        upload(
                reuseOriginal
                        ? Map.of(compiledKey, compiledBytes)
                        : Map.of(newOriginalKey, originalBytes, compiledKey, compiledBytes));
        timing.mark("storage");
        String originalName =
                reuseOriginal
                        ? null
                        : original.getOriginalFilename().replace('\\', '/').replaceAll("^.*/", "");
        try {
            var saved =
                    tx.execute(
                            status ->
                                    persist(
                                            templateId,
                                            request,
                                            fields,
                                            fieldsJson,
                                            user,
                                            newOriginalKey,
                                            originalName,
                                            originalHash,
                                            compiledKey,
                                            compiledHash));
            // nằm trong transaction ngoài (sao chép): nếu transaction đó rollback sau thì xóa file
            if (TransactionSynchronizationManager.isSynchronizationActive())
                TransactionSynchronizationManager.registerSynchronization(
                        new TransactionSynchronization() {
                            @Override
                            public void afterCompletion(int status) {
                                if (status != STATUS_COMMITTED) cleanup(newKeys);
                            }
                        });
            timing.mark("db");
            log.info("Template {} saved in {}", saved.id(), timing.summary());
            return saved;
        } catch (RuntimeException e) {
            cleanup(newKeys);
            throw e;
        }
    }

    /**
     * Các trường hợp bị từ chối biết trước khi tải lên (không ghi file nào): thêm phiên bản cho
     * biểu mẫu của engine đã gỡ (v1/v2: phải làm lại trên v3), dùng lại file gốc nhưng không phải
     * file của phiên bản trước. Kiểm tra lại dưới khóa dòng trong {@link #persist}.
     */
    private void precheck(String templateId, String reusedOriginalHash) {
        if (templateId == null) return;
        var latest =
                versions.findTopByFormTemplateIdOrderByVersionNumberDesc(templateId)
                        .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_VERSION_NOT_FOUND));
        TemplateEngines.requireV3(latest);
        if (reusedOriginalHash != null && !reusedOriginalHash.equals(latest.getOriginalSha256()))
            throw new MarkerTemplateValidationException(
                    "File gốc đã thay đổi: hãy gửi lại file gốc.");
    }

    /**
     * Các file được ghi vào kho lưu trữ đồng thời (virtual thread: I/O chặn mà không giữ platform
     * thread).
     */
    private void upload(Map<String, byte[]> files) {
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var jobs =
                    files.entrySet().stream()
                            .map(
                                    f ->
                                            CompletableFuture.runAsync(
                                                    () ->
                                                            storage.store(
                                                                    new ByteArrayInputStream(
                                                                            f.getValue()),
                                                                    "",
                                                                    f.getKey()),
                                                    pool))
                            .toList();
            CompletableFuture.allOf(jobs.toArray(CompletableFuture[]::new)).join();
        } catch (CompletionException e) {
            cleanup(new ArrayList<>(files.keySet()));
            if (e.getCause() instanceof RuntimeException r) throw r;
            throw new AppException(ErrorCode.TEMPLATE_FILE_UPLOAD_FAILED);
        }
    }

    private MarkerTemplateUploadResponse persist(
            String templateId,
            MarkerTemplateUploadRequest request,
            List<fit.iuh.innovation.dto.request.form.MarkerFieldSchema> fields,
            String fieldsJson,
            String user,
            String newOriginalKey,
            String originalName,
            String originalHash,
            String compiledKey,
            String compiledHash) {
        FormTemplate template;
        TemplateVersion previous = null;
        int number;
        String roundId = request.innovationRoundId();
        if (templateId == null) {
            var round =
                    roundId == null || roundId.isBlank() || roundId.equals("library")
                            ? null
                            : rounds.findById(roundId)
                                    .orElseThrow(
                                            () ->
                                                    new AppException(
                                                            ErrorCode.INNOVATION_ROUND_NOT_FOUND));
            fit.iuh.innovation.service.form.support.TemplateRoundGuard.requireEditable(
                    round, request.templateType());
            fit.iuh.innovation.service.form.support.TemplateModuleAccess.require(
                    request.templateType());
            template =
                    FormTemplate.builder()
                            .innovationRound(round)
                            .isLibraryTemplate(round == null)
                            .createdBy(user)
                            .build();
            number = 1;
        } else {
            template =
                    templates
                            .findForMarkerUpdate(templateId)
                            .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_NOT_FOUND));
            fit.iuh.innovation.service.form.support.TemplateRoundGuard.requireEditable(
                    template.getInnovationRound(), template.getTemplateType());
            fit.iuh.innovation.service.form.support.TemplateModuleAccess.require(
                    request.templateType());
            var latest =
                    versions.findTopByFormTemplateIdOrderByVersionNumberDesc(templateId)
                            .orElseThrow(
                                    () -> new AppException(ErrorCode.TEMPLATE_VERSION_NOT_FOUND));
            previous = latest;
            TemplateEngines.requireV3(latest);
            String currentRound =
                    template.getInnovationRound() == null
                            ? "library"
                            : template.getInnovationRound().getId();
            String requestedRound = roundId == null || roundId.isBlank() ? "library" : roundId;
            if (!currentRound.equals(requestedRound))
                throw new MarkerTemplateValidationException(
                        "Không thể đổi đợt qua API lưu phiên bản.");
            number = latest.getVersionNumber() + 1;
        }
        // file gốc dùng lại phải đúng là file của phiên bản trước
        // (kiểm tra dưới khóa dòng)
        String originalKey = newOriginalKey;
        if (originalKey == null) {
            if (previous == null
                    || previous.getOriginalFilePath() == null
                    || !originalHash.equals(previous.getOriginalSha256()))
                throw new MarkerTemplateValidationException(
                        "File gốc đã thay đổi: hãy gửi lại file gốc.");
            originalKey = previous.getOriginalFilePath();
        }
        template.setName(request.name().trim());
        template.setDescription(request.description());
        template.setTemplateType(request.templateType());
        template.setTargetAudience(request.targetAudience());
        if (originalName != null) template.setOriginalFileName(originalName);
        template.setStatus(TemplateStatus.DRAFT);
        template.setUpdatedBy(user);
        template.setTemplateFilePath(compiledKey);
        template = templates.save(template);
        var version =
                TemplateVersion.builder()
                        .formTemplate(template)
                        .versionNumber(number)
                        .fileKey(compiledKey)
                        .engineVersion(TemplateEngines.V3)
                        .schemaVersion(2)
                        .originalFilePath(originalKey)
                        .compiledFilePath(compiledKey)
                        .originalSha256(originalHash)
                        .compiledSha256(compiledHash)
                        .fieldsV2Json(fieldsJson)
                        .createdBy(user)
                        .build();
        if (previous != null) previous.setArchived(true);
        // một lần flush cho biểu mẫu, phiên bản mới và phiên bản trước được lưu trữ;
        // insert lỗi thì việc lưu thất bại
        version = versions.saveAndFlush(version);
        return new MarkerTemplateUploadResponse(
                template.getId(),
                template.getName(),
                template.getStatus(),
                TemplateVersionInfo.from(version));
    }

    /** Các phiên bản của biểu mẫu, mới nhất trước. */
    @Transactional(readOnly = true)
    public List<TemplateVersionInfo> listVersions(String templateId) {
        if (!templates.existsById(templateId)) throw new AppException(ErrorCode.TEMPLATE_NOT_FOUND);
        return versions.findByFormTemplateIdOrderByVersionNumberDesc(templateId).stream()
                .map(TemplateVersionInfo::from)
                .toList();
    }

    /**
     * ETag mạnh của file đã lưu: SHA-256 của nó (file v3 đã biên dịch được trả về sau khi sửa lỗi
     * OOXML, nên có tag riêng).
     */
    @Transactional(readOnly = true)
    public String etag(String templateId, String versionId, String kind) {
        var version =
                versions.findById(versionId)
                        .filter(v -> v.getFormTemplate().getId().equals(templateId))
                        .orElse(null);
        if (version == null || !TemplateEngines.isV3(version)) return null;
        String sha =
                switch (kind) {
                    case "original" -> version.getOriginalSha256();
                    case "compiled" ->
                            version.getCompiledSha256() == null
                                    ? null
                                    : version.getCompiledSha256() + "-r";
                    default -> null;
                };
        return sha == null ? null : "\"" + sha + "\"";
    }

    /**
     * Tải file {@code original} hoặc {@code compiled}; file compiled được sửa OOXML trước khi trả
     * về.
     */
    @Transactional(readOnly = true)
    public Resource download(String templateId, String versionId, String kind) {
        var version =
                versions.findById(versionId)
                        .filter(v -> v.getFormTemplate().getId().equals(templateId))
                        .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_VERSION_NOT_FOUND));
        TemplateEngines.requireV3(version);
        String key =
                switch (kind) {
                    case "original" -> version.getOriginalFilePath();
                    case "compiled" -> version.getCompiledFilePath();
                    default ->
                            throw new MarkerTemplateValidationException(
                                    "Chỉ tải được original hoặc compiled.");
                };
        if (key == null || key.isBlank())
            throw new MarkerTemplateValidationException("Phiên bản thiếu file " + kind);
        if (kind.equals("compiled")) {
            // biểu mẫu v3 lưu trước khi có OoxmlRepair: trả về file Word mở được
            try (var in = storage.loadAsResource(key).getInputStream()) {
                return new org.springframework.core.io.ByteArrayResource(
                        fit.iuh.innovation.service.form.sdt.OoxmlRepair.repair(in.readAllBytes()));
            } catch (IOException e) {
                throw new AppException(ErrorCode.TEMPLATE_FILE_UPLOAD_FAILED);
            }
        }
        return storage.loadAsResource(key);
    }

    private byte[] read(MultipartFile file) {
        if (file == null
                || file.isEmpty()
                || file.getSize() > 32 * 1024 * 1024
                || file.getOriginalFilename() == null
                || !file.getOriginalFilename().toLowerCase(Locale.ROOT).endsWith(".docx"))
            throw new MarkerTemplateValidationException(
                    "Cần file .docx hợp lệ, không vượt quá 32 MB.");
        try {
            return file.getBytes();
        } catch (java.io.IOException e) {
            throw new AppException(ErrorCode.TEMPLATE_FILE_UPLOAD_FAILED);
        }
    }

    private static String hash(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private void cleanup(List<String> keys) {
        for (var key : keys)
            try {
                storage.delete(key);
            } catch (RuntimeException e) {
                log.warn("Could not clean failed marker upload {}", key, e);
            }
    }
}
