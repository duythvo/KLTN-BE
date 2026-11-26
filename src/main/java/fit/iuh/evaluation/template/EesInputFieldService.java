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
        List<MarkerFieldSchema> fields = templateFields(code, periodId);
        if (fields == null) return List.of();
        Set<String> known = knownNames(code);
        return fields.stream().filter(f -> f != null && f.name() != null && isInput(f, known)).toList();
    }

    /**
     * Phương án A — form sinh theo mẫu: ô người điền nhập (theo thứ tự trong mẫu), bind = ý nghĩa nghiệp vụ (khoá dữ liệu hệ thống
     * mà ô đó điền, vd. politicalIdeology, strengths) hoặc null nếu là biến mới (lưu vào "Thông tin bổ sung").
     */
    public record FormField(MarkerFieldSchema field, String bind) {}

    /** Báo cáo thành tích tập thể (Mẫu 4 / 5): các ô đơn vị nhập, lưu trong collectiveReportJson của hồ sơ đơn vị. */
    public static final List<String> COLLECTIVE_BINDS = List.of("address", "phone", "website", "establishmentHistory", "organizationOverview",
            "functionsAndTasks", "tasksResult", "measuresAndCauses", "partyPolicyCompliance", "partyAndUnionActivities");

    /** Ô người điền nhập trực tiếp theo chức năng (ý nghĩa nghiệp vụ); các bước sau đọc đúng các khoá này. */
    public static final Map<String, List<String>> USER_BINDS = Map.of(
            "MAU_01", List.of("position", "politicalIdeology", "ethicsLifestyle", "workStyle", "disciplineSense", "taskPerformance",
                    "serviceAttitude", "unitOperationResult", "leadershipCapacity", "solidarityCapacity", "strengths", "weaknesses", "remedies"),
            "MAU_02", List.of("position", "politicalIdeology", "ethicsLifestyle", "workStyle", "disciplineSense", "taskPerformance",
                    "serviceAttitude", "strengths", "weaknesses", "remedies"),
            // Mẫu 6: "ethnicity" là ô Dân tộc, tôn giáo (FE nhập 2 ô, ghép khi điền)
            "MAU_06_CSTDCS", List.of("birthDate", "gender", "ethnicity", "homeTown", "residence", "position", "educationLevel",
                    "degree", "duties", "results"),
            "MAU_03", List.of("politicalIdeology", "ethicsLifestyle", "disciplineAwareness", "workStyle", "dutyAssessment",
                    "leadershipAssessment", "weaknesses"),
            // mẫu đơn vị (giai đoạn bình xét): ô Trưởng khoa nhập; Mẫu 07 ii2 = chọn mức II.2, ii3 = số nhiệm vụ khác (điểm do hệ thống tính)
            "MAU_1_TO_TRINH", List.of("proposalNumber"),
            "MAU_4_TAP_THE_LDTT", COLLECTIVE_BINDS,
            "MAU_5_TAP_THE_LDXS", COLLECTIVE_BINDS,
            "MAU_07_DON_VI", List.of("i1", "i2", "i3", "i4", "i5", "ii2", "ii3"));

    @Transactional(readOnly = true)
    public List<FormField> formFields(String code, String periodId) {
        List<MarkerFieldSchema> fields = templateFields(code, periodId);
        if (fields == null) return List.of();
        Map<String, String> keyOf = catalogKeys(code);
        List<String> binds = USER_BINDS.getOrDefault(code, List.of());
        Set<String> known = knownNames(code);
        List<FormField> out = new ArrayList<>();
        for (var f : fields) {
            if (f == null || f.name() == null) continue;
            String key = bindOf(f, keyOf);
            if (key != null && binds.contains(key)) {
                // mẫu dựng từ bộ gốc gắn cả ô người điền với 'Dữ liệu hệ thống' (nguồn = khoá trang gửi): bỏ nguồn để thành ô nhập
                if (f.compute() == null && f.fillStep() == null) out.add(new FormField(withoutSource(f), key));
            } else if (isInput(f, known)) {
                out.add(new FormField(f, null));
            }
        }
        return out;
    }

    /**
     * Form sinh hoàn toàn theo mẫu (Mẫu 6): kiểm mọi ô người điền nhập của mẫu đợt. valueOf(ô) = giá trị đã lưu
     * (ô bind đọc khoá nghiệp vụ, biến mới đọc extraValues). Trả false nếu chức năng chưa có mẫu V3 (dùng bộ ô cố định).
     */
    @Transactional(readOnly = true)
    public boolean requireValidForm(String code, String periodId, java.util.function.Function<FormField, Object> valueOf, String what) {
        if (templateFields(code, periodId) == null) return false;
        return requireValidForm(code, periodId, formFields(code, periodId), valueOf, what);
    }

    /** Kiểm một bộ ô cho sẵn (vd. phần nhận xét lãnh đạo) theo kiểu / bắt buộc của mẫu. */
    public boolean requireValidForm(String code, String periodId, List<FormField> form, java.util.function.Function<FormField, Object> valueOf, String what) {
        Map<String, Object> values = new HashMap<>();
        for (FormField f : form) {
            Object v = valueOf.apply(f);
            if (v != null) values.put(f.field().name(), v);
        }
        try {
            validator.validate(form.stream().map(FormField::field).toList(), values, true);
        } catch (MarkerTemplateValidationException e) {
            throw new AppException(ErrorCode.INVALID_REQUEST, what + " chưa hợp lệ: " + e.getMessage());
        }
        return true;
    }

    /**
     * Phần nhận xét của lãnh đạo trực tiếp (Mẫu 01/02 mục III) sinh theo mẫu: ô gắn "nhận xét lãnh đạo" (bind leaderComment) và biến mới
     * tên bắt đầu "leader" (phần người kê khai không thấy). Ý kiến tập thể, ngày ký, chữ ký, họ tên lãnh đạo do hệ thống điền.
     */
    @Transactional(readOnly = true)
    public List<FormField> leaderFields(String code, String periodId) {
        List<MarkerFieldSchema> fields = templateFields(code, periodId);
        if (fields == null) return List.of();
        Map<String, String> keyOf = catalogKeys(code);
        Set<String> known = knownNames(code);
        List<FormField> out = new ArrayList<>();
        for (var f : fields) {
            if (f == null || f.name() == null || f.compute() != null || f.fillStep() != null) continue;
            if ("leaderComment".equals(bindOf(f, keyOf))) { out.add(new FormField(withoutSource(f), "leaderComment")); continue; }
            String n = norm(f.name());
            if (f.source() == null && f.signer() == null && !"signature".equalsIgnoreCase(f.type()) && !"image".equalsIgnoreCase(f.type())
                    && n.startsWith("leader") && !known.contains(n)) out.add(new FormField(f, null));
        }
        return out;
    }

    /** Khoá nghiệp vụ người điền nhập có trong mẫu của đợt (rỗng nếu chức năng chưa có mẫu V3 — không hỏi ô nào). */
    @Transactional(readOnly = true)
    public Set<String> askedBinds(String code, String periodId) {
        if (templateFields(code, periodId) == null) return Set.of();
        Set<String> out = new HashSet<>();
        for (FormField f : formFields(code, periodId)) if (f.bind() != null) out.add(f.bind());
        return out;
    }

    /** Ô bắt buộc (theo mẫu) trong số các khoá nghiệp vụ người điền nhập. */
    @Transactional(readOnly = true)
    public Set<String> requiredBinds(String code, String periodId) {
        if (templateFields(code, periodId) == null) return Set.of();
        Set<String> out = new HashSet<>();
        for (FormField f : formFields(code, periodId)) if (f.bind() != null && Boolean.TRUE.equals(f.field().required())) out.add(f.bind());
        return out;
    }

    /** Khoá nghiệp vụ có trong mẫu của đợt (null = chức năng chưa có mẫu V3 → dùng bộ ô cố định như trước). */
    @Transactional(readOnly = true)
    public Set<String> presentBinds(String code, String periodId) {
        List<MarkerFieldSchema> fields = templateFields(code, periodId);
        if (fields == null) return null;
        Map<String, String> keyOf = catalogKeys(code);
        Set<String> out = new HashSet<>();
        for (var f : fields) if (f != null && f.name() != null && bindOf(f, keyOf) != null) out.add(bindOf(f, keyOf));
        return out;
    }

    /** Khoá nghiệp vụ của biến: nguồn 'Dữ liệu hệ thống' (khoá danh mục) nếu có, không thì tên biến trùng khoá / mã danh mục. */
    private static String bindOf(MarkerFieldSchema f, Map<String, String> keyOf) {
        if (f.source() != null && "system".equals(f.source().kind()) && f.source().key() != null) {
            String k = keyOf.get(norm(f.source().key()));
            if (k != null) return k;
        }
        return keyOf.get(norm(f.name()));
    }

    private static MarkerFieldSchema withoutSource(MarkerFieldSchema f) {
        if (f.source() == null) return f;
        return new MarkerFieldSchema(f.name(), f.label(), f.type(), f.required(), f.options(), f.optionKeys(), f.columns(), f.pattern(), f.format(),
                f.signature(), f.confidence(), f.textStyle(), f.smartType(), f.userFieldKey(), f.repeatable(), f.placeholder(), null,
                f.min(), f.max(), f.preset(), f.signer(), f.compute(), f.fillStep(), f.section());
    }

    /** Trường của mẫu V3 chức năng dùng trong đợt (mẫu đợt đã ghim, không có thì mẫu gắn chung); null nếu chưa có mẫu V3. */
    private List<MarkerFieldSchema> templateFields(String code, String periodId) {
        var pinned = periodTemplates.resolve(code, new SourceContext(null, null, null, null, periodId, null, null, null)).orElse(null);
        String templateId = pinned != null ? pinned.getTemplateId() : defaults.boundId(code);
        if (templateId == null) return null;
        var version = pinned != null ? versions.findById(pinned.getVersionId()).orElse(null)
                : versions.findTopByFormTemplateIdOrderByVersionNumberDesc(templateId).orElse(null);
        if (version == null || version.getFieldsV2Json() == null) return null;
        try {
            return List.of(JSON.readValue(version.getFieldsV2Json(), MarkerFieldSchema[].class));
        } catch (Exception e) {
            return null;
        }
    }

    /** Tên biến (khoá / mã tiếng Việt, đã chuẩn hoá) → khoá nghiệp vụ, theo danh mục của chức năng. */
    private Map<String, String> catalogKeys(String code) {
        Map<String, String> out = new HashMap<>();
        for (var e : catalog.catalog().entries()) {
            if (e.slots() == null || !e.slots().contains(code) && !(code.equals("MAU_02") && e.slots().contains("MAU_01"))) continue;
            out.put(norm(e.key()), e.key());
            if (e.code() != null) out.put(norm(e.code()), e.key());
        }
        return out;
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
