package fit.iuh.evaluation.template;

import com.fasterxml.jackson.databind.ObjectMapper;
import fit.iuh.evaluation.controller.EvaluationFormTemplateController;
import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.dto.request.form.SourceContext;
import fit.iuh.innovation.repository.form.TemplateVersionRepository;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import fit.iuh.innovation.service.form.marker.MarkerValueValidator;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Ô nhập tự sinh (deploy_v6, giống form Mẫu 1/2 bên sáng kiến): biến của mẫu V3 mà hệ thống không có dữ liệu thì người điền
 * nhập trong mục "Thông tin bổ sung". Không thành ô nhập: dữ liệu hệ thống (source), tự tính (compute), ô ký (signer),
 * do bước ký sau điền (fillStep), biến trang của chức năng tự gửi (danh mục: slots / biến mặc định của chức năng) và — chặn
 * cứng — phần nhận xét lãnh đạo / cấp Trường (tên bắt đầu school, leader, bgh).
 */
@Service
@RequiredArgsConstructor
public class EesInputFieldService {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final List<String> BLOCKED_PREFIXES = List.of("school", "leader", "bgh");

    private final PeriodTemplateService periodTemplates;
    private final EesDefaultTemplates defaults;
    private final TemplateVersionRepository versions;
    private final EesDataCatalog catalog;
    private final MarkerValueValidator validator;

    @Transactional(readOnly = true)
    public List<MarkerFieldSchema> inputFields(String code, String periodId) {
        var pinned = periodTemplates.resolve(code, new SourceContext(null, null, null, null, periodId, null, null, null)).orElse(null);
        String templateId = pinned != null ? pinned.getTemplateId() : defaults.boundId(code);
        if (templateId == null) return List.of();
        var version = pinned != null ? versions.findById(pinned.getVersionId()).orElse(null)
                : versions.findTopByFormTemplateIdOrderByVersionNumberDesc(templateId).orElse(null);
        if (version == null || version.getFieldsV2Json() == null) return List.of();
        List<MarkerFieldSchema> fields;
        try {
            fields = List.of(JSON.readValue(version.getFieldsV2Json(), MarkerFieldSchema[].class));
        } catch (Exception e) {
            return List.of();
        }
        Set<String> known = knownNames(code);
        return fields.stream().filter(f -> f != null && f.name() != null && isInput(f, known)).toList();
    }

    /** Nộp hồ sơ: ô bắt buộc của mục "Thông tin bổ sung" phải có giá trị hợp lệ. */
    public void requireValid(String code, String periodId, Map<String, Object> values) {
        var fields = inputFields(code, periodId);
        if (fields.isEmpty()) return;
        try {
            validator.validate(fields, values == null ? Map.of() : values, true);
        } catch (MarkerTemplateValidationException e) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Thông tin bổ sung chưa hợp lệ: " + e.getMessage());
        }
    }

    static boolean isInput(MarkerFieldSchema f, Set<String> known) {
        if (f.source() != null || f.compute() != null || f.signer() != null || f.fillStep() != null) return false;
        if ("signature".equalsIgnoreCase(f.type()) || "image".equalsIgnoreCase(f.type())) return false;
        String n = norm(f.name());
        if (known.contains(n)) return false;
        return BLOCKED_PREFIXES.stream().noneMatch(n::startsWith);
    }

    /** Biến chức năng tự điền: biến mặc định của chức năng + mục danh mục hệ thống tự lấy / trang của chức năng gửi. */
    private Set<String> knownNames(String code) {
        Set<String> out = new HashSet<>();
        EvaluationFormTemplateController.TEMPLATES.stream().filter(t -> t.code().equals(code))
                .forEach(t -> t.variables().forEach(v -> out.add(norm(v))));
        for (var e : catalog.catalog().entries()) {
            if (!Boolean.TRUE.equals(e.server()) && (e.slots() == null || !e.slots().contains(code))) continue;
            out.add(norm(e.key()));
            if (e.code() != null) out.add(norm(e.code()));
        }
        return out;
    }

    static String norm(String name) {
        return name == null ? "" : name.replace("_", "").toLowerCase(Locale.ROOT);
    }
}
