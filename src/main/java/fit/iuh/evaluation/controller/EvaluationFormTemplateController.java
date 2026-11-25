package fit.iuh.evaluation.controller;

import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.service.storage.FileStorageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Cấu hình mẫu biểu Word của module đánh giá viên chức: Phòng TC-HC thay file mẫu (.docx có biến {tenBien}) mà không cần
 * triển khai lại. Mẫu tải lên lưu trên kho file (MinIO) tại {@code templates/evaluation/forms/<MÃ>.docx}; chưa có thì giao diện
 * dùng mẫu mặc định đi kèm ứng dụng.
 * shortcut: chỉ thay nguyên file và kiểm tra biến, chưa có trình soạn mẫu / lịch sử phiên bản như module sáng kiến —
 * nâng cấp khi cần nhiều phiên bản mẫu song song.
 */
@RestController
@RequestMapping("/api/ees/v1/form-templates")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearer-key")
@Tag(name = "EES - Form templates", description = "Cấu hình mẫu biểu Word đánh giá viên chức")
public class EvaluationFormTemplateController {

    static final String DIR = "templates/evaluation/forms";
    static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final String ADMINS = "hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')";
    private static final Pattern TAG = Pattern.compile("\\{[#/%^]?([A-Za-z0-9_]+)}");

    /** Mẫu cấu hình được: mã, tên, các biến mẫu mặc định dùng (hệ thống điền khi xuất). */
    public record FormTemplate(String code, String name, List<String> variables) {}

    public static final List<FormTemplate> TEMPLATES = List.of(
            new FormTemplate("MAU_01", "Mẫu 01 — Phiếu đánh giá, xếp loại viên chức", List.of("academicYear", "fullName", "position",
                    "departmentName", "politicalIdeology", "ethicsLifestyle", "workStyle", "disciplineSense", "taskPerformance",
                    "serviceAttitude", "unitOperationResult", "leadershipCapacity", "solidarityCapacity", "strengths", "weaknesses",
                    "remedies", "selfRating", "signDay", "signMonth", "signYear", "signatureImage", "collectiveOpinion", "leaderComment", "leaderSignature", "leaderName", "leaderSignDay", "leaderSignMonth", "leaderSignYear", "schoolComment", "schoolRatingText", "schoolSignature", "schoolSignerName", "schoolSignDay", "schoolSignMonth", "schoolSignYear")),
            new FormTemplate("MAU_02", "Mẫu 02 — Phiếu đánh giá người lao động", List.of("academicYear", "fullName", "position",
                    "departmentName", "politicalIdeology", "ethicsLifestyle", "workStyle", "disciplineSense", "taskPerformance",
                    "serviceAttitude", "strengths", "weaknesses", "remedies", "selfRating", "signDay", "signMonth", "signYear",
                    "signatureImage", "collectiveOpinion", "leaderComment", "leaderSignature", "leaderName", "leaderSignDay", "leaderSignMonth", "leaderSignYear", "schoolComment", "schoolRatingText", "schoolSignature", "schoolSignerName", "schoolSignDay", "schoolSignMonth", "schoolSignYear")),
            new FormTemplate("MAU_03", "Mẫu 03 — Nhận xét của cấp ủy chi bộ", List.of("partyCellDisplay", "partyCellProperName",
                    "fullName", "position", "departmentName", "politicalIdeology", "ethicsLifestyle", "disciplineAwareness", "workStyle", "dutyAssessment", "leadershipAssessment",
                    "weaknesses", "signDay", "signMonth", "signYear", "secretarySignature", "secretaryName")),
            new FormTemplate("MAU_06_CSTDCS", "Mẫu 6 — Báo cáo thành tích đề nghị CSTĐCS", List.of("departmentName", "fullName",
                    "birthDate", "gender", "ethnicity", "homeTown", "residence", "position", "educationLevel", "degree", "duties",
                    "results", "initiatives", "name", "coauthor", "summary", "scope", "prevYear", "prevRating", "prevDecision",
                    "titlesHistory", "awardsHistory", "year", "content", "decision", "signDay", "signMonth", "signYear",
                    "signatureImage")),
            new FormTemplate("MAU_1_TO_TRINH", "Mẫu 1 — Tờ trình đề nghị khen thưởng (đơn vị)", List.of("departmentName", "proposalNumber",
                    "signDay", "signMonth", "signYear", "academicYear", "unitRatingWord", "unitTitle", "ldttCount", "cstdcsCount", "leaderSignature", "leaderName", "guidanceNumber", "guidanceDay", "guidanceMonth", "guidanceYear")),
            new FormTemplate("MAU_2_BIEN_BAN", "Mẫu 2 — Biên bản họp thi đua đơn vị", List.of("departmentName", "signDay", "signMonth",
                    "signYear", "meetingDay", "meetingMonth", "meetingYear", "meetingLocation", "academicYear", "attendeeText", "absentText",
                    "chairmanName", "chairmanPosition", "secretaryName", "secretaryPosition", "unitTitle", "ldttCount", "cstdcsCount", "endHour", "endMinute", "secretarySignature", "leaderSignature", "agreeCount", "attendeeCount", "agreeRatio")),
            new FormTemplate("MAU_4_TAP_THE_LDTT", "Mẫu 4 — Báo cáo thành tích Tập thể Lao động tiên tiến", collective()),
            new FormTemplate("MAU_5_TAP_THE_LDXS", "Mẫu 5 — Báo cáo thành tích Tập thể Lao động xuất sắc", collective()),
            new FormTemplate("MAU_07_DON_VI", "Mẫu 07 — Phiếu đánh giá, xếp loại chất lượng đơn vị", List.of("departmentName", "academicYear",
                    "i1", "i2", "i3", "i4", "i5", "totalI", "ii1", "ii1_1", "ii1_2", "ii1_3", "ii1_4", "ii2", "ii2_1", "ii2_2", "ii2_3",
                    "ii2_4", "ii2_5", "ii3", "totalII", "cb1", "cb2", "cb3", "cb4", "signDay", "signMonth", "signYear", "leaderSignature", "leaderName",
                    // PHASE-15: phần Nhà trường (cột BGH, ghi chú, xếp loại, chữ ký)
                    "si1", "si2", "si3", "si4", "si5", "stotalI", "sii1", "sii1_1", "sii1_2", "sii1_3", "sii1_4", "sii2", "sii2_1", "sii2_2",
                    "sii2_3", "sii2_4", "sii2_5", "sii3", "stotalII", "ni1", "ni2", "ni3", "ni4", "ni5", "nii1", "nii2", "scb1", "scb2", "scb3", "scb4",
                    "schoolSignDay", "schoolSignMonth", "schoolSignYear", "schoolSignature", "schoolSignerName")),
            new FormTemplate("QD_KHEN_THUONG", "Quyết định công nhận danh hiệu thi đua (kèm danh sách)", List.of("academicYear", "decisionNumber",
                    "signDay", "signMonth", "signYear", "signerTitle", "signerName", "signature", "cstdcsCount", "ldttCount", "collectiveCount",
                    "cstdcs", "ldtt", "collectives")),
            new FormTemplate("BIEN_BAN_HD_TRUONG", "Biên bản họp Hội đồng Thi đua – Khen thưởng trường", List.of("academicYear", "signDay",
                    "signMonth", "signYear", "meetingDate", "attendeeCount", "ldtt", "ceiling", "groupA", "slots", "passedCount", "candidates",
                    "signerName", "signature")));

    private static List<String> collective() {
        return List.of("signDay", "signMonth", "signYear", "departmentName", "address", "phone", "website", "establishmentHistory",
                "organizationOverview", "functionsAndTasks", "tasksResult", "measuresAndCauses", "partyPolicyCompliance",
                "partyAndUnionActivities", "emulationHistory", "awardHistory", "year", "title", "awardForm", "decisionInfo",
                "unitLeaderSignature", "signatureImage", "unitLeaderName");
    }

    /** v3TemplateId / v3TemplateName: mẫu trình soạn V3 đang gắn (null = xuất bằng mẫu {tenBien}). */
    public record TemplateStatus(String code, String name, List<String> variables, boolean custom, String v3TemplateId, String v3TemplateName) {}

    /** Kết quả tải lên: biến có trong file, biến mẫu mặc định có mà file mới thiếu, biến lạ hệ thống không điền. */
    public record UploadResult(String code, List<String> found, List<String> missing, List<String> unknown) {}

    private final FileStorageService storage;
    private final fit.iuh.innovation.service.form.marker.MarkerDocumentService markerDocuments;
    private final fit.iuh.innovation.repository.form.TemplateVersionRepository templateVersions;
    private final jakarta.persistence.EntityManager em;
    private final fit.iuh.evaluation.template.EesDataCatalog dataCatalog;
    private final fit.iuh.innovation.service.form.marker.TemplateSourceResolver sourceResolver;

    private final fit.iuh.evaluation.template.EesDefaultTemplates defaultTemplates;
    private final fit.iuh.evaluation.template.PeriodTemplateService periodTemplates;
    private final fit.iuh.evaluation.template.EesInputFieldService inputFields;
    private final fit.iuh.evaluation.template.SupplementService supplements;
    private final fit.iuh.evaluation.template.EesSchoolFieldCleaner schoolFieldCleaner;

    @GetMapping("/{code}/leader-fields")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Phần nhận xét của lãnh đạo (Mẫu 01/02 III) sinh theo mẫu: ô nhận xét + biến mới của lãnh đạo")
    public ApiResponse<List<fit.iuh.evaluation.template.EesInputFieldService.FormField>> leaderFields(
            @PathVariable String code, @RequestParam(required = false) String periodId) {
        template(code);
        return ApiResponse.<List<fit.iuh.evaluation.template.EesInputFieldService.FormField>>builder().result(inputFields.leaderFields(code, periodId)).build();
    }

    @GetMapping("/{code}/form-fields")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Form sinh theo mẫu: ô người điền nhập theo thứ tự trong mẫu, kèm ý nghĩa nghiệp vụ (bind) của từng ô")
    public ApiResponse<List<fit.iuh.evaluation.template.EesInputFieldService.FormField>> formFields(
            @PathVariable String code, @RequestParam(required = false) String periodId) {
        template(code);
        return ApiResponse.<List<fit.iuh.evaluation.template.EesInputFieldService.FormField>>builder().result(inputFields.formFields(code, periodId)).build();
    }

    @GetMapping("/school-fields")
    @PreAuthorize(ADMINS)
    @Operation(summary = "Xem trước biến cấp Trường / BGH sẽ bỏ khỏi các mẫu đang dùng")
    public ApiResponse<List<fit.iuh.evaluation.template.EesSchoolFieldCleaner.Change>> schoolFieldsPreview() {
        return ApiResponse.<List<fit.iuh.evaluation.template.EesSchoolFieldCleaner.Change>>builder().result(schoolFieldCleaner.preview()).build();
    }

    @PostMapping("/school-fields/remove")
    @PreAuthorize(ADMINS)
    @Operation(summary = "Bỏ biến cấp Trường / BGH khỏi các mẫu đang dùng (mỗi mẫu thành phiên bản mới, nội dung Word giữ nguyên)")
    public ApiResponse<List<fit.iuh.evaluation.template.EesSchoolFieldCleaner.Change>> removeSchoolFields() {
        String actor = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<List<fit.iuh.evaluation.template.EesSchoolFieldCleaner.Change>>builder().result(schoolFieldCleaner.apply(actor)).build();
    }

    @GetMapping("/supplements")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Mẫu bổ sung của đợt cho một hồ sơ: ownerType PERSON (hồ sơ cá nhân) | PARTY (chi bộ nhận xét) | UNIT (hồ sơ đơn vị)")
    public ApiResponse<List<fit.iuh.evaluation.template.SupplementService.Item>> supplementItems(@RequestParam String periodId,
            @RequestParam fit.iuh.evaluation.template.SupplementValue.OwnerType ownerType, @RequestParam String ownerId) {
        return ApiResponse.<List<fit.iuh.evaluation.template.SupplementService.Item>>builder().result(supplements.items(periodId, ownerType, ownerId)).build();
    }

    @PutMapping("/supplements/{templateId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Lưu giá trị một mẫu bổ sung của hồ sơ")
    public ApiResponse<fit.iuh.evaluation.template.SupplementService.Item> saveSupplement(@PathVariable String templateId, @RequestParam String periodId,
            @RequestParam fit.iuh.evaluation.template.SupplementValue.OwnerType ownerType, @RequestParam String ownerId,
            @RequestBody java.util.Map<String, Object> values) {
        return ApiResponse.<fit.iuh.evaluation.template.SupplementService.Item>builder().result(supplements.save(periodId, ownerType, ownerId, templateId, values)).build();
    }

    @GetMapping("/supplements/dossier/{dossierId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Mẫu bổ sung trong bộ hồ sơ đơn vị: của đơn vị, từng người và chi bộ nhận xét")
    public ApiResponse<fit.iuh.evaluation.template.SupplementService.DossierItems> supplementsOfDossier(@PathVariable String dossierId) {
        return ApiResponse.<fit.iuh.evaluation.template.SupplementService.DossierItems>builder().result(supplements.byDossier(dossierId)).build();
    }

    @PostMapping("/supplements/{templateId}/render")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Điền mẫu bổ sung (phiên bản đợt đã ghim theo ngữ cảnh; không có thì bản mới nhất)")
    public ResponseEntity<byte[]> renderSupplement(@PathVariable String templateId, @RequestBody RenderRequest request) {
        var context = request == null ? null : request.context();
        var pin = periodTemplates.resolve(fit.iuh.evaluation.template.SupplementService.CODE_PREFIX + templateId, context).orElse(null);
        var version = pin != null ? templateVersions.findById(pin.getVersionId()).orElseThrow() : latestV3(templateId);
        if (!fit.iuh.evaluation.template.SupplementService.TYPE.equalsIgnoreCase(version.getFormTemplate().getTemplateType()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Không phải mẫu bổ sung.");
        java.util.Map<String, Object> values = request == null || request.values() == null ? java.util.Map.of() : request.values();
        byte[] out = markerDocuments.preview(templateId, version.getId(), values, context);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .body(out);
    }

    @GetMapping("/{code}/input-fields")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Ô nhập tự sinh của chức năng: biến của mẫu V3 (mẫu đợt nếu có periodId) mà hệ thống không có dữ liệu")
    public ApiResponse<List<fit.iuh.innovation.dto.request.form.MarkerFieldSchema>> inputFields(
            @PathVariable String code, @RequestParam(required = false) String periodId) {
        template(code);
        return ApiResponse.<List<fit.iuh.innovation.dto.request.form.MarkerFieldSchema>>builder().result(inputFields.inputFields(code, periodId)).build();
    }

    @GetMapping("/period/{periodId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Biểu mẫu của đợt: mỗi chức năng ghim một phiên bản mẫu V3")
    public ApiResponse<List<fit.iuh.evaluation.template.PeriodTemplateService.Pinned>> periodTemplates(@PathVariable String periodId) {
        return ApiResponse.<List<fit.iuh.evaluation.template.PeriodTemplateService.Pinned>>builder().result(periodTemplates.list(periodId)).build();
    }

    @PutMapping("/period/{periodId}")
    @PreAuthorize(ADMINS)
    @Operation(summary = "Chọn mẫu cho đợt nháp (mã chức năng → id mẫu V3); ghim phiên bản mới nhất")
    public ApiResponse<List<fit.iuh.evaluation.template.PeriodTemplateService.Pinned>> pinPeriodTemplates(
            @PathVariable String periodId, @RequestBody java.util.Map<String, String> templates) {
        var period = em.find(fit.iuh.evaluation.entity.EvaluationPeriod.class, periodId);
        if (period == null) throw new AppException(ErrorCode.PERIOD_NOT_FOUND);
        return ApiResponse.<List<fit.iuh.evaluation.template.PeriodTemplateService.Pinned>>builder().result(periodTemplates.pin(period, templates)).build();
    }

    @PostMapping("/{code}/v3/default")
    @PreAuthorize(ADMINS)
    @Operation(summary = "Dựng mẫu V3 từ bộ biểu mẫu gốc (bỏ dòng hướng dẫn, biến đã chọn dữ liệu) và dùng cho chức năng")
    public ApiResponse<fit.iuh.evaluation.template.EesDefaultTemplates.Created> fromDefault(@PathVariable String code) {
        template(code);
        return ApiResponse.<fit.iuh.evaluation.template.EesDefaultTemplates.Created>builder().result(defaultTemplates.create(code, true)).build();
    }

    @GetMapping("/data-catalog")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Danh mục “Dữ liệu thông minh” cho biểu mẫu đánh giá viên chức / thi đua (nhóm, chức năng, mục dữ liệu)")
    public ApiResponse<fit.iuh.evaluation.template.EesDataCatalog.Catalog> dataCatalog() {
        return ApiResponse.<fit.iuh.evaluation.template.EesDataCatalog.Catalog>builder().result(dataCatalog.catalog()).build();
    }
    private static final com.fasterxml.jackson.databind.ObjectMapper JSON = new com.fasterxml.jackson.databind.ObjectMapper()
            .configure(com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    // ------------------------------------------------------------------ trình soạn V3 (PHASE-13)
    // Mẫu V3 được soạn ở /templates-v3 (mẫu thư viện, không gắn đợt sáng kiến). Ở đây chỉ GẮN mẫu vào biểu mẫu và GỌI render của V3 —
    // không sửa module sáng kiến. Hệ thống gửi giá trị đã định dạng (ngày dd/MM/yyyy, số…) → trường V3 dùng kiểu văn bản / bảng / ảnh.

    /** Một trường của mẫu V3 (cột nếu là bảng). */
    public record V3Field(String name, String label, String type, List<V3Field> columns, fit.iuh.innovation.dto.request.form.FieldSource source) {
        public V3Field(String name, String label, String type, List<V3Field> columns) { this(name, label, type, columns, null); }
        boolean system() { return source != null && "system".equals(source.kind()) && source.key() != null; }
    }
    /** type: loại mẫu (EES:MAU_01…) — chọn mẫu cho đúng chức năng; audience: đối tượng của mẫu. */
    public record V3Option(String id, String name, Integer version, List<V3Field> fields, String type, String audience) {}
    /** Kết quả gắn: tên trường không có trong danh mục biến, biến danh mục chưa có trường, trường sai kiểu. */
    public record V3Check(String code, String templateId, List<String> unknown, List<String> missing, List<String> wrongType) {}
    public record BindRequest(String templateId) {}
    /** context: đợt / đơn vị / người / hồ sơ để hệ thống tự điền các trường "Dữ liệu hệ thống" của mẫu. */
    public record RenderRequest(java.util.Map<String, Object> values, fit.iuh.innovation.dto.request.form.SourceContext context) {
        public RenderRequest(java.util.Map<String, Object> values) { this(values, null); }
    }

    private static final java.util.Set<String> FORMATTED_TYPES = java.util.Set.of("date", "number", "currency");

    @GetMapping("/v3-options")
    @PreAuthorize(ADMINS)
    @Operation(summary = "Mẫu trình soạn V3 dùng được cho biểu mẫu đánh giá viên chức (mẫu thư viện, bản mới nhất)")
    public ApiResponse<List<V3Option>> v3Options() {
        var versions = em.createQuery("select v from TemplateVersion v join fetch v.formTemplate t where v.engineVersion = 'v3'"
                + " and t.innovationRound is null and upper(t.templateType) like 'EES:%' and v.versionNumber = (select max(v2.versionNumber) from TemplateVersion v2 where v2.formTemplate = t)"
                + " order by t.name", fit.iuh.innovation.entity.TemplateVersion.class).getResultList();
        return ApiResponse.<List<V3Option>>builder().result(versions.stream()
                .map(v -> new V3Option(v.getFormTemplate().getId(), v.getFormTemplate().getName(), v.getVersionNumber(), fields(v),
                        v.getFormTemplate().getTemplateType(), v.getFormTemplate().getTargetAudience())).toList()).build();
    }

    @PutMapping("/{code}/v3")
    @PreAuthorize(ADMINS)
    @Operation(summary = "Gắn mẫu V3 cho biểu mẫu (kiểm tra tên / kiểu trường với danh mục biến)")
    public ApiResponse<V3Check> bindV3(@PathVariable String code, @RequestBody BindRequest request) throws Exception {
        FormTemplate t = template(code);
        var version = latestV3(request == null ? null : request.templateId());
        if (!fit.iuh.innovation.service.form.TemplateModuleAccess.isEes(version.getFormTemplate().getTemplateType()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chỉ gắn được biểu mẫu thuộc module đánh giá viên chức (loại EES:…).");
        List<String> names = new ArrayList<>(), wrong = new ArrayList<>();
        for (V3Field f : fields(version)) collect(f, names, wrong);
        if (!wrong.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Trường dùng kiểu ngày / số — hệ thống gửi giá trị đã định dạng, "
                + "hãy đổi sang kiểu Văn bản: " + String.join(", ", wrong));
        // V3 đặt mã biến bằng chữ thường không dấu ("{departmentName}" → departmentname): so tên không phân biệt hoa thường / "_"
        Set<String> catalog = new HashSet<>(t.variables().stream().map(EvaluationFormTemplateController::norm).toList());
        Set<String> fieldNames = new HashSet<>(names.stream().map(EvaluationFormTemplateController::norm).toList());
        List<String> unknown = names.stream().filter(n -> !catalog.contains(norm(n))).toList();
        if (names.isEmpty() || unknown.size() == names.size())
            throw new AppException(ErrorCode.INVALID_REQUEST, "Mẫu V3 không có trường nào trùng tên biến của " + t.name() + ".");
        List<String> missing = t.variables().stream().filter(v -> !fieldNames.contains(norm(v))).toList();
        storage.store(new ByteArrayInputStream(JSON.writeValueAsBytes(java.util.Map.of("templateId", request.templateId()))), DIR, code + ".v3.json");
        return ApiResponse.<V3Check>builder().result(new V3Check(code, request.templateId(), unknown, missing, wrong)).build();
    }

    @DeleteMapping("/{code}/v3")
    @PreAuthorize(ADMINS)
    @Operation(summary = "Bỏ gắn mẫu V3 (quay về mẫu {tenBien})")
    public ApiResponse<String> unbindV3(@PathVariable String code) {
        template(code);
        if (boundV3(code) != null) storage.delete(DIR + "/" + code + ".v3.json");
        return ApiResponse.<String>builder().result("Đã bỏ gắn mẫu V3.").build();
    }

    @PostMapping("/MAU_3/xlsx")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Mẫu 3 — điền bảng tổng hợp đề nghị khen thưởng vào file Excel gốc (giữ nguyên định dạng)")
    public ResponseEntity<byte[]> mau03(@RequestBody fit.iuh.evaluation.export.Mau03Workbook.Data data) throws Exception {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(fit.iuh.evaluation.export.Mau03Workbook.fill(data));
    }

    @PostMapping("/{code}/render")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Điền biểu mẫu bằng mẫu V3 đang gắn (phiên bản mới nhất); 404 nếu chưa gắn")
    public ResponseEntity<byte[]> render(@PathVariable String code, @RequestBody RenderRequest request) {
        template(code);
        // mẫu đợt đã ghim (theo đợt / hồ sơ trong ngữ cảnh) → đúng phiên bản đó; chưa ghim → mẫu gắn chung, bản mới nhất
        var pinned = periodTemplates.resolve(code, request == null ? null : request.context()).orElse(null);
        String templateId = pinned != null ? pinned.getTemplateId() : boundV3(code);
        if (templateId == null) return ResponseEntity.notFound().build();
        var version = pinned != null ? templateVersions.findById(pinned.getVersionId()).orElseThrow() : latestV3(templateId);
        java.util.Map<String, Object> values = request == null || request.values() == null ? java.util.Map.of() : request.values();
        byte[] out = markerDocuments.preview(templateId, version.getId(), withPageData(remap(values, fields(version)), values, version), request.context());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .body(out);
    }

    private fit.iuh.innovation.entity.TemplateVersion latestV3(String templateId) {
        if (templateId == null || templateId.isBlank()) throw new AppException(ErrorCode.INVALID_REQUEST, "Chọn mẫu V3.");
        var version = templateVersions.findTopByFormTemplateIdOrderByVersionNumberDesc(templateId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Mẫu V3 không tồn tại hoặc chưa có phiên bản."));
        if (!"v3".equals(version.getEngineVersion()))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Phiên bản mới nhất của mẫu không phải trình soạn V3.");
        return version;
    }

    private static List<V3Field> fields(fit.iuh.innovation.entity.TemplateVersion v) {
        try {
            return v.getFieldsV2Json() == null ? List.of() : List.of(JSON.readValue(v.getFieldsV2Json(), V3Field[].class));
        } catch (Exception e) {
            return List.of();
        }
    }

    static String norm(String name) {
        return name == null ? "" : name.replace("_", "").toLowerCase(Locale.ROOT);
    }

    /** Đổi khoá dữ liệu sang đúng mã trường của mẫu V3 (khớp không phân biệt hoa thường / "_"), kể cả cột của bảng lặp. */
    @SuppressWarnings("unchecked")
    static java.util.Map<String, Object> remap(java.util.Map<String, Object> values, List<V3Field> fields) {
        java.util.Map<String, Object> byNorm = new HashMap<>();
        values.forEach((k, v) -> byNorm.putIfAbsent(norm(k), v));
        java.util.Map<String, Object> out = new LinkedHashMap<>(values);
        for (V3Field f : fields) {
            if (f == null || f.name() == null || !byNorm.containsKey(norm(f.name()))) continue;
            Object v = byNorm.get(norm(f.name()));
            if (f.columns() != null && !f.columns().isEmpty() && v instanceof List<?> rows) {
                List<Object> mapped = new ArrayList<>();
                for (Object row : rows) mapped.add(row instanceof java.util.Map<?, ?> r ? remap((java.util.Map<String, Object>) r, f.columns()) : row);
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
    java.util.Map<String, Object> withPageData(java.util.Map<String, Object> mapped, java.util.Map<String, Object> page,
                                               fit.iuh.innovation.entity.TemplateVersion version) {
        java.util.Map<String, Object> out = new LinkedHashMap<>(mapped);
        for (var f : sourceResolver.fields(version)) {
            if (f.source() == null || !"system".equals(f.source().kind()) || f.source().params() != null) continue;
            Object fromPage = page.get(f.source().key());
            if (fromPage == null || fromPage instanceof String str && str.isBlank()) continue;
            if (f.columns() != null && fromPage instanceof List<?> rows) {
                List<Object> mappedRows = new ArrayList<>();
                for (Object row : rows) {
                    if (!(row instanceof java.util.Map<?, ?> r)) continue;
                    java.util.Map<String, Object> m = new LinkedHashMap<>();
                    for (var c : f.columns()) m.put(c.name(), c.source() == null ? r.get(c.name()) : r.get(c.source().key()));
                    mappedRows.add(m);
                }
                fromPage = mappedRows;
            } else if (fromPage instanceof Number || fromPage instanceof Boolean) fromPage = String.valueOf(fromPage);
            out.put(f.name(), fromPage);
        }
        return out;
    }

    private static void collect(V3Field f, List<String> names, List<String> wrong) {
        if (f == null || f.name() == null) return;
        if (f.system()) { names.add(f.source().key()); return; } // hệ thống tự định dạng; cột lấy theo danh sách
        names.add(f.name());
        if (f.type() != null && FORMATTED_TYPES.contains(f.type())) wrong.add(f.name());
        if (f.columns() != null) f.columns().forEach(c -> collect(c, names, wrong));
    }

    private String boundV3(String code) {
        try (var in = storage.loadAsResource(DIR + "/" + code + ".v3.json").getInputStream()) {
            Object id = JSON.readValue(in.readAllBytes(), java.util.Map.class).get("templateId");
            return id == null ? null : id.toString();
        } catch (Exception notBound) {
            return null;
        }
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Danh sách mẫu biểu cấu hình được và mẫu nào đang dùng file tải lên")
    public ApiResponse<List<TemplateStatus>> list() {
        return ApiResponse.<List<TemplateStatus>>builder()
                .result(TEMPLATES.stream().map(t -> {
                    String v3 = boundV3(t.code());
                    var tpl = v3 == null ? null : em.find(fit.iuh.innovation.entity.FormTemplate.class, v3);
                    return new TemplateStatus(t.code(), t.name(), t.variables(), custom(t.code()) != null, tpl == null ? null : v3, tpl == null ? null : tpl.getName());
                }).toList())
                .build();
    }

    @GetMapping("/{code}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Tải mẫu đã tải lên; 404 nếu đang dùng mẫu mặc định")
    public ResponseEntity<Resource> download(@PathVariable String code) {
        template(code);
        Resource r = custom(code);
        if (r == null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .body(r);
    }

    @PutMapping(value = "/{code}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(ADMINS)
    @Operation(summary = "Thay mẫu biểu bằng file .docx mới (tối đa 5 MB)")
    public ApiResponse<UploadResult> upload(@PathVariable String code, @RequestParam("file") MultipartFile file) throws Exception {
        FormTemplate t = template(code);
        if (file == null || file.isEmpty() || file.getSize() > MAX_BYTES)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chọn file .docx, tối đa 5 MB.");
        String name = Optional.ofNullable(file.getOriginalFilename()).orElse("").toLowerCase(Locale.ROOT);
        if (!name.endsWith(".docx")) throw new AppException(ErrorCode.INVALID_REQUEST, "Chỉ nhận file Word .docx.");
        byte[] bytes = file.getBytes();
        String xml = documentXml(bytes);
        if (xml == null) throw new AppException(ErrorCode.INVALID_REQUEST, "File không phải tài liệu Word hợp lệ (thiếu word/document.xml).");

        // Biến có thể bị Word tách qua nhiều run: ghép toàn bộ chữ trước khi tìm.
        StringBuilder text = new StringBuilder();
        Matcher run = Pattern.compile("<w:t[^>]*>([^<]*)</w:t>").matcher(xml);
        while (run.find()) text.append(run.group(1));
        Set<String> found = new LinkedHashSet<>();
        Matcher m = TAG.matcher(text);
        while (m.find()) found.add(m.group(1));
        if (found.isEmpty())
            throw new AppException(ErrorCode.INVALID_REQUEST, "File không có biến {tenBien} nào — hệ thống sẽ không điền được dữ liệu.");

        storage.store(new ByteArrayInputStream(bytes), DIR, t.code() + ".docx");
        List<String> missing = t.variables().stream().filter(v -> !found.contains(v)).toList();
        List<String> unknown = found.stream().filter(v -> !t.variables().contains(v)).toList();
        return ApiResponse.<UploadResult>builder().result(new UploadResult(t.code(), List.copyOf(found), missing, unknown)).build();
    }

    @DeleteMapping("/{code}")
    @PreAuthorize(ADMINS)
    @Operation(summary = "Khôi phục mẫu mặc định (xóa file đã tải lên)")
    public ApiResponse<String> reset(@PathVariable String code) {
        template(code);
        if (custom(code) != null) storage.delete(DIR + "/" + code + ".docx");
        return ApiResponse.<String>builder().result("Đã khôi phục mẫu mặc định.").build();
    }

    private static FormTemplate template(String code) {
        return TEMPLATES.stream().filter(t -> t.code().equals(code)).findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Mẫu biểu không tồn tại: " + code));
    }

    /** File mẫu đã tải lên; null nếu chưa có (hoặc kho file không truy cập được → dùng mẫu mặc định). */
    private Resource custom(String code) {
        try {
            Resource r = storage.loadAsResource(DIR + "/" + code + ".docx");
            return r != null && r.exists() ? r : null;
        } catch (Exception notFound) {
            return null;
        }
    }

    private static String documentXml(byte[] docx) {
        try (InputStream in = new ByteArrayInputStream(docx); ZipInputStream zip = new ZipInputStream(in)) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                if ("word/document.xml".equals(e.getName())) return new String(zip.readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (Exception ignored) {
            // không phải file zip
        }
        return null;
    }
}
