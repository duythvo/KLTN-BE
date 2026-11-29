package fit.iuh.evaluation.template;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.dto.request.form.SourceContext;
import fit.iuh.innovation.entity.TemplateVersion;
import fit.iuh.innovation.repository.form.TemplateVersionRepository;
import fit.iuh.innovation.service.form.marker.TemplateSourceResolver;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.service.storage.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Chọn đúng mẫu V3 cho một tài liệu đánh giá viên chức và chuẩn bị giá trị trước khi điền — dùng chung cho xuất file
 * ({@code /form-templates/{code}/render}) và chốt bộ hồ sơ đã nộp.
 * Thứ tự chọn mẫu: mẫu đợt đã ghim (theo ngữ cảnh) → mẫu gắn chung của chức năng ({@code <code>.v3.json}), bản mới nhất.
 */
@Component
@RequiredArgsConstructor
public class EesDocumentRenderer {
    /** Thư mục cấu hình mẫu biểu (trùng {@code EvaluationFormTemplateController.DIR}). */
    public static final String DIR = "templates/evaluation/forms";
    private static final com.fasterxml.jackson.databind.ObjectMapper JSON = new com.fasterxml.jackson.databind.ObjectMapper();

    private final PeriodTemplateService periodTemplates;
    private final TemplateVersionRepository versions;
    private final FileStorageService storage;
    private final TemplateSourceResolver sourceResolver;

    /** Mẫu và phiên bản dùng để điền. */
    public record Target(String templateId, TemplateVersion version) {}

    /** Mẫu của chức năng (Mẫu 01, 03, 6, 07…); null khi chưa có mẫu V3 nào (trang tự điền mẫu {tenBien} trên trình duyệt). */
    public Target form(String code, SourceContext context) {
        var pinned = periodTemplates.resolve(code, context).orElse(null);
        if (pinned != null) return new Target(pinned.getTemplateId(), versions.findById(pinned.getVersionId())
                .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_VERSION_NOT_FOUND)));
        String bound = boundV3(code);
        return bound == null ? null : new Target(bound, latestV3(bound));
    }

    /** Mẫu bổ sung: phiên bản đợt đã ghim, không có thì bản mới nhất. */
    public Target supplement(String templateId, SourceContext context) {
        var pin = periodTemplates.resolve(SupplementServiceImpl.CODE_PREFIX + templateId, context).orElse(null);
        var version = pin != null ? versions.findById(pin.getVersionId()).orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_VERSION_NOT_FOUND))
                : latestV3(templateId);
        if (!SupplementServiceImpl.TYPE.equalsIgnoreCase(version.getFormTemplate().getTemplateType()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Không phải mẫu bổ sung.");
        return new Target(templateId, version);
    }

    /** Mẫu V3 đang gắn chung cho chức năng; null nếu chưa gắn. */
    public String boundV3(String code) {
        return fit.iuh.evaluation.archive.SnapshotMemo.get(List.of("boundV3", code), () -> { // lần chốt bộ hồ sơ: đọc kho file một lần
            try (var in = storage.loadAsResource(DIR + "/" + code + ".v3.json").getInputStream()) {
                Object id = JSON.readValue(in.readAllBytes(), Map.class).get("templateId");
                return id == null ? null : id.toString();
            } catch (Exception notBound) {
                return null;
            }
        });
    }

    public TemplateVersion latestV3(String templateId) {
        if (templateId == null || templateId.isBlank()) throw new AppException(ErrorCode.INVALID_REQUEST, "Chọn mẫu V3.");
        var version = versions.findTopByFormTemplateIdOrderByVersionNumberDesc(templateId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Mẫu V3 không tồn tại hoặc chưa có phiên bản."));
        if (!"v3".equals(version.getEngineVersion()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Phiên bản mới nhất của mẫu không phải trình soạn V3.");
        return version;
    }

    /** Giá trị trang của chức năng gửi → đúng mã trường của mẫu (Mẫu 01, 03, 6, 07…). */
    public Map<String, Object> formValues(Map<String, Object> values, TemplateVersion version) {
        Map<String, Object> page = values == null ? Map.of() : values;
        var fields = sourceResolver.fields(version);
        return withPageData(remap(page, fields), page, fields);
    }

    /** Giá trị đã chốt: "Dữ liệu hệ thống" lấy một lần theo ngữ cảnh (giá trị trang đã gửi được giữ nguyên). */
    public TemplateSourceResolver.Resolved resolve(TemplateVersion version, Map<String, Object> values, SourceContext context) {
        return sourceResolver.resolve(version, values, context);
    }

    static String norm(String name) {
        return name == null ? "" : name.replace("_", "").toLowerCase(Locale.ROOT);
    }

    /** Đổi khoá dữ liệu sang đúng mã trường của mẫu V3 (khớp không phân biệt hoa thường / "_"), kể cả cột của bảng lặp. */
    @SuppressWarnings("unchecked")
    static Map<String, Object> remap(Map<String, Object> values, List<MarkerFieldSchema> fields) {
        Map<String, Object> byNorm = new HashMap<>();
        values.forEach((k, v) -> byNorm.putIfAbsent(norm(k), v));
        Map<String, Object> out = new LinkedHashMap<>(values);
        for (MarkerFieldSchema f : fields) {
            if (f == null || f.name() == null || !byNorm.containsKey(norm(f.name()))) continue;
            Object v = byNorm.get(norm(f.name()));
            if (f.columns() != null && !f.columns().isEmpty() && v instanceof List<?> rows) {
                List<Object> mapped = new ArrayList<>();
                for (Object row : rows) mapped.add(row instanceof Map<?, ?> r ? remap((Map<String, Object>) r, f.columns()) : row);
                v = mapped;
            }
            // trường Văn bản của V3 chỉ nhận chữ: số đếm (ldttCount…) gửi dạng số → đổi sang chữ như mẫu mặc định
            if (v instanceof Number || v instanceof Boolean) v = String.valueOf(v);
            out.put(f.name(), v);
        }
        return out;
    }

    /**
     * Trường "Dữ liệu hệ thống" mà trang của chức năng gửi theo mã danh mục (bản đang soạn, chưa lưu) → đúng tên trường của mẫu
     * (cột của bảng theo cột danh sách). Phần còn lại (danh sách danh hiệu theo mốc, quyết định…) do render tự tính theo ngữ cảnh.
     */
    static Map<String, Object> withPageData(Map<String, Object> mapped, Map<String, Object> page, List<MarkerFieldSchema> fields) {
        Map<String, Object> out = new LinkedHashMap<>(mapped);
        for (var f : fields) {
            if (f.source() == null || !"system".equals(f.source().kind()) || f.source().params() != null) continue;
            Object fromPage = page.get(f.source().key());
            if (fromPage == null || fromPage instanceof String str && str.isBlank()) continue;
            if (f.columns() != null && fromPage instanceof List<?> rows) {
                List<Object> mappedRows = new ArrayList<>();
                for (Object row : rows) {
                    if (!(row instanceof Map<?, ?> r)) continue;
                    Map<String, Object> m = new LinkedHashMap<>();
                    for (var c : f.columns()) m.put(c.name(), c.source() == null ? r.get(c.name()) : r.get(c.source().key()));
                    mappedRows.add(m);
                }
                fromPage = mappedRows;
            } else if (fromPage instanceof Number || fromPage instanceof Boolean) fromPage = String.valueOf(fromPage);
            out.put(f.name(), fromPage);
        }
        return out;
    }
}
