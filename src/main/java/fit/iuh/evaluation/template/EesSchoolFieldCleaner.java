package fit.iuh.evaluation.template;

import com.fasterxml.jackson.databind.ObjectMapper;
import fit.iuh.evaluation.controller.EvaluationFormTemplateController;
import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.entity.TemplateVersion;
import fit.iuh.innovation.repository.form.TemplateVersionRepository;
import fit.iuh.innovation.service.form.sdt.DocxXml;
import fit.iuh.innovation.service.form.sdt.SdtInspector;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.service.storage.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Bỏ biến cấp Trường khỏi mẫu đang dùng (không còn cấp Trường): chữ ký / họ tên / ngày ký / nhận xét / xếp loại của Nhà trường,
 * Ban giám hiệu, người có thẩm quyền; Mẫu 07 cột BGH, ghi chú, ô xếp loại của Nhà trường. Chỉ bỏ BIẾN — nội dung chữ trong Word
 * giữ nguyên (ô biến được gỡ, chữ bên trong để lại). Mỗi mẫu thành phiên bản mới; phiên bản cũ (hồ sơ / đợt đã ghim) giữ nguyên.
 */
@Component
@RequiredArgsConstructor
public class EesSchoolFieldCleaner {

    public record Change(String code, String templateId, String templateName, Integer version, List<String> removed) {}

    private static final ObjectMapper JSON = new ObjectMapper();
    /** Mẫu 07: cột Ban giám hiệu (si…, sii…, stotal…), ghi chú (ni…, nii…), ô xếp loại Nhà trường (scb…). */
    private static final Pattern MAU07_SCHOOL = Pattern.compile("^(si|sii|stotal|ni|nii|scb)[0-9_iI]*$");

    private final EesDefaultTemplates defaults;
    private final TemplateVersionRepository versions;
    private final FileStorageService storage;
    private final SdtInspector inspector;
    private final EesDataCatalog catalog;

    /** Xem trước: mẫu đang gắn của từng chức năng và các biến cấp Trường sẽ bỏ. */
    @Transactional(readOnly = true)
    public List<Change> preview() {
        Set<String> school = schoolNames();
        List<Change> out = new ArrayList<>();
        for (var t : EvaluationFormTemplateController.TEMPLATES) {
            var v = latest(t.code());
            if (v == null) continue;
            List<String> removed = new ArrayList<>();
            for (var f : fields(v)) collectRemoved(f, school, removed);
            if (!removed.isEmpty())
                out.add(new Change(t.code(), v.getFormTemplate().getId(), v.getFormTemplate().getName(), v.getVersionNumber(), removed));
        }
        return out;
    }

    /** Áp dụng: mỗi mẫu có biến cấp Trường thành phiên bản mới (bỏ biến khỏi cấu hình, gỡ ô biến trong file biên dịch). */
    @Transactional
    public List<Change> apply(String actor) {
        Set<String> school = schoolNames();
        List<Change> done = new ArrayList<>();
        for (Change c : preview()) {
            var v = latest(c.code());
            List<MarkerFieldSchema> kept = new ArrayList<>();
            for (var f : fields(v)) {
                if (isSchool(f, school)) continue;
                if (f.columns() != null && f.columns().stream().anyMatch(col -> isSchool(col, school)))
                    f = withColumns(f, f.columns().stream().filter(col -> !isSchool(col, school)).toList());
                kept.add(f);
            }
            byte[] compiled;
            try (var in = storage.loadAsResource(v.getCompiledFilePath()).getInputStream()) {
                compiled = unwrap(in.readAllBytes(), school);
            } catch (AppException e) {
                throw e;
            } catch (Exception e) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Không đọc được file mẫu \"" + c.templateName() + "\".");
            }
            String key = storage.store(new ByteArrayInputStream(compiled), "templates/marker/" + c.templateId() + "/v" + (v.getVersionNumber() + 1), "compiled.docx");
            String json;
            try {
                json = JSON.writeValueAsString(kept);
            } catch (Exception e) {
                throw new AppException(ErrorCode.INVALID_REQUEST, "Không lưu được cấu hình mẫu.");
            }
            versions.save(TemplateVersion.builder().formTemplate(v.getFormTemplate()).versionNumber(v.getVersionNumber() + 1)
                    .fileKey(key).engineVersion(v.getEngineVersion()).schemaVersion(v.getSchemaVersion())
                    .originalFilePath(v.getOriginalFilePath()).originalSha256(v.getOriginalSha256())
                    .compiledFilePath(key).compiledSha256(sha256(compiled)).fieldsV2Json(json)
                    .createdAt(new Date()).createdBy(actor).build());
            v.getFormTemplate().setTemplateFilePath(key);
            done.add(c);
        }
        return done;
    }

    // ── nội bộ ──

    /** Tên biến cấp Trường (so không phân biệt hoa thường / "_"): mục Nhà trường của danh mục + cột BGH / ghi chú Mẫu 07. */
    Set<String> schoolNames() {
        Set<String> out = new HashSet<>();
        for (var e : catalog.catalog().entries()) {
            String k = e.key() == null ? "" : e.key();
            if (k.startsWith("school") || MAU07_SCHOOL.matcher(k).matches()) {
                out.add(norm(k));
                if (e.code() != null) out.add(norm(e.code()));
            }
        }
        return out;
    }

    static boolean isSchool(MarkerFieldSchema f, Set<String> school) {
        if (f == null || f.name() == null) return false;
        String n = norm(f.name());
        if (school.contains(n) || n.startsWith("school")) return true;
        // mẫu dựng từ bộ gốc: biến gắn "Dữ liệu hệ thống" — nhận theo khoá nguồn (schoolSignature, si1…)
        if (f.source() != null && f.source().key() != null && (school.contains(norm(f.source().key())) || norm(f.source().key()).startsWith("school"))) return true;
        return f.signer() != null && "SCHOOL_ROLE".equals(f.signer().kind()); // ô ký của Nhà trường / BGH / người có thẩm quyền
    }

    private static void collectRemoved(MarkerFieldSchema f, Set<String> school, List<String> out) {
        if (isSchool(f, school)) { out.add(f.name()); return; }
        if (f.columns() != null) f.columns().stream().filter(c -> isSchool(c, school)).forEach(c -> out.add(f.name() + "." + c.name()));
    }

    /** Gỡ ô biến (content control) của biến cấp Trường, giữ nguyên chữ / hình bên trong. */
    private byte[] unwrap(byte[] docx, Set<String> school) {
        var pkg = DocxXml.open(docx);
        for (var info : inspector.inspect(pkg)) {
            String key = info.column() != null ? info.column() : info.key();
            if (key == null || !(school.contains(norm(key)) || norm(key).startsWith("school"))) continue;
            var sdt = info.element();
            var parent = sdt.getParentNode();
            if (parent == null) continue; // đã gỡ cùng ô cha
            var content = DocxXml.child(sdt, "sdtContent");
            if (content != null) for (var c : DocxXml.children(content)) parent.insertBefore(c, sdt);
            parent.removeChild(sdt);
            pkg.markChanged(info.part());
        }
        return pkg.write();
    }

    private TemplateVersion latest(String code) {
        String id = defaults.boundId(code);
        return id == null ? null : versions.findTopByFormTemplateIdOrderByVersionNumberDesc(id).orElse(null);
    }

    private static List<MarkerFieldSchema> fields(TemplateVersion v) {
        try {
            return v.getFieldsV2Json() == null ? List.of() : List.of(JSON.readValue(v.getFieldsV2Json(), MarkerFieldSchema[].class));
        } catch (Exception e) {
            return List.of();
        }
    }

    private static MarkerFieldSchema withColumns(MarkerFieldSchema f, List<MarkerFieldSchema> cols) {
        return new MarkerFieldSchema(f.name(), f.label(), f.type(), f.required(), f.options(), f.optionKeys(), cols, f.pattern(), f.format(),
                f.signature(), f.confidence(), f.textStyle(), f.smartType(), f.userFieldKey(), f.repeatable(), f.placeholder(), f.source(),
                f.min(), f.max(), f.preset(), f.signer(), f.compute(), f.fillStep(), f.section());
    }

    static String norm(String s) {
        return s == null ? "" : s.replace("_", "").toLowerCase(Locale.ROOT);
    }

    private static String sha256(byte[] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
