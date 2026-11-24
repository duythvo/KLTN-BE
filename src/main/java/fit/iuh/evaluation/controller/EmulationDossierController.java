package fit.iuh.evaluation.controller;

import fit.iuh.evaluation.dto.EmulationDossierRequestDto;
import fit.iuh.evaluation.dto.EmulationDossierResponseDto;
import fit.iuh.evaluation.service.EmulationDossierService;
import fit.iuh.shared.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/ees/v1/emulation-dossiers")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
@Tag(name = "EES - Unit Emulation Dossier (Module 3)", description = "Bình xét Thi đua cấp Đơn vị (Tờ trình 01, Biên bản 02, Trần 15%)")
public class EmulationDossierController {

    EmulationDossierService emulationDossierService;
    fit.iuh.evaluation.storage.EvaluationFileStorage fileStorage;
    fit.iuh.evaluation.policy.EvaluationAccessPolicy access;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'TRUONG_KHOA', 'TRUONG_DON_VI', 'QUAN_TRI_VIEN_KHOA', 'THU_KY', 'ADMIN_TCHC', 'TV_HOI_DONG_TRUONG', 'CHU_TICH_HD_TRUONG')")
    @Operation(summary = "Lấy hồ sơ bình xét thi đua của đơn vị")
    public ApiResponse<EmulationDossierResponseDto> getDossier(
            @RequestParam String periodId,
            @RequestParam String departmentId
    ) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<EmulationDossierResponseDto>builder()
                .result(emulationDossierService.getDossier(periodId, departmentId, actorPersonalId))
                .build();
    }

    @PostMapping("/draft")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'TRUONG_KHOA', 'TRUONG_DON_VI', 'THU_KY')")
    @Operation(summary = "Lưu bản nháp hồ sơ thi đua đơn vị (Tờ trình 01, Biên bản 02, Danh sách đề xuất)")
    public ApiResponse<EmulationDossierResponseDto> saveDraft(@RequestBody @Valid EmulationDossierRequestDto request) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<EmulationDossierResponseDto>builder()
                .result(emulationDossierService.saveDraft(request, actorPersonalId))
                .build();
    }

    @PostMapping("/submit")
    @PreAuthorize("hasAnyRole('TRUONG_KHOA', 'TRUONG_DON_VI')") // chỉ trưởng đơn vị ký duyệt & nộp
    @Operation(summary = "Trưởng đơn vị nộp chính thức hồ sơ thi đua (kiểm soát trần 15% CSTĐCS, khóa bi quan, scan chữ ký)")
    public ApiResponse<EmulationDossierResponseDto> submitDossier(@RequestBody @Valid EmulationDossierRequestDto request) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<EmulationDossierResponseDto>builder()
                .result(emulationDossierService.submitDossier(request, actorPersonalId))
                .build();
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Hội đồng cấp Trường phê duyệt gói hồ sơ thi đua của đơn vị")
    public ApiResponse<EmulationDossierResponseDto> approveDossier(
            @PathVariable String id,
            @RequestParam(required = false) String councilNote
    ) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<EmulationDossierResponseDto>builder()
                .result(emulationDossierService.approveDossier(id, councilNote, actorPersonalId))
                .build();
    }

    @PostMapping("/{id}/return")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Hội đồng cấp Trường trả về hồ sơ thi đua yêu cầu đơn vị chỉnh sửa")
    public ApiResponse<EmulationDossierResponseDto> returnDossier(
            @PathVariable String id,
            @RequestParam String reason
    ) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<EmulationDossierResponseDto>builder()
                .result(emulationDossierService.returnDossier(id, reason, actorPersonalId))
                .build();
    }

    @GetMapping("/by-period")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Lấy toàn bộ hồ sơ thi đua của các đơn vị trong đợt")
    public ApiResponse<List<EmulationDossierResponseDto>> getDossiersByPeriod(@RequestParam String periodId) {
        return ApiResponse.<List<EmulationDossierResponseDto>>builder()
                .result(emulationDossierService.getDossiersByPeriod(periodId))
                .build();
    }

    @PostMapping("/minutes/request")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'TRUONG_KHOA', 'TRUONG_DON_VI', 'THU_KY')")
    @Operation(summary = "Gửi thư ký cuộc họp yêu cầu ký biên bản họp thi đua (Mẫu 2)")
    public ApiResponse<EmulationDossierResponseDto> requestMinutes(@RequestParam String periodId, @RequestParam String departmentId) {
        String actor = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<EmulationDossierResponseDto>builder().result(emulationDossierService.requestMinutesSignature(periodId, departmentId, actor)).build();
    }

    @GetMapping("/{id}/minutes")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Biên bản họp thi đua để thư ký cuộc họp xem trước khi ký")
    public ApiResponse<java.util.Map<String, Object>> getMinutes(@PathVariable String id) {
        String actor = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<java.util.Map<String, Object>>builder().result(emulationDossierService.getMinutes(id, actor)).build();
    }

    @PutMapping("/{id}/minutes")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Thư ký cuộc họp (hoặc quản lý đơn vị) lưu thông tin cuộc họp in vào biên bản (Mẫu 2)")
    public ApiResponse<java.util.Map<String, Object>> saveMinutes(@PathVariable String id, @RequestBody java.util.Map<String, String> body) {
        String actor = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<java.util.Map<String, Object>>builder().result(emulationDossierService.saveMinutesInfo(id, body, actor)).build();
    }

    @PostMapping("/{id}/minutes/sign")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Thư ký cuộc họp ký biên bản bằng chữ ký Profile (chưa có thì gửi kèm ảnh chữ ký, lưu vào Profile)")
    public ApiResponse<java.util.Map<String, Object>> signMinutes(@PathVariable String id, @RequestBody(required = false) java.util.Map<String, String> body) {
        String actor = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<java.util.Map<String, Object>>builder()
                .result(emulationDossierService.signMinutes(id, body == null ? null : body.get("signature"), actor)).build();
    }

    @PostMapping("/{id}/minutes/reject")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Thư ký cuộc họp báo sai biên bản (kèm nội dung cần sửa)")
    public ApiResponse<java.util.Map<String, Object>> rejectMinutes(@PathVariable String id, @RequestBody java.util.Map<String, String> body) {
        String actor = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<java.util.Map<String, Object>>builder().result(emulationDossierService.rejectMinutes(id, body.get("reason"), actor)).build();
    }

    @GetMapping("/leader-comments")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'TRUONG_KHOA', 'TRUONG_DON_VI', 'QUAN_TRI_VIEN_KHOA', 'THU_KY', 'ADMIN_TCHC', 'TV_HOI_DONG_TRUONG', 'CHU_TICH_HD_TRUONG')")
    @Operation(summary = "Nhận xét của lãnh đạo (Mẫu 01/02 III) và ý kiến tập thể của từng người")
    public ApiResponse<java.util.Map<String, Object>> leaderComments(@RequestParam String periodId, @RequestParam String departmentId) {
        String actor = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<java.util.Map<String, Object>>builder().result(emulationDossierService.getLeaderComments(periodId, departmentId, actor)).build();
    }

    public record LeaderCommentRequest(String periodId, String departmentId, java.util.List<String> evaluationIds, String comment) {}

    @PutMapping("/leader-comments")
    @PreAuthorize("hasAnyRole('TRUONG_KHOA', 'TRUONG_DON_VI')")
    @Operation(summary = "Áp dụng một nhận xét của lãnh đạo cho nhiều người (sau khi họp xong)")
    public ApiResponse<java.util.Map<String, Object>> applyLeaderComment(@RequestBody LeaderCommentRequest r) {
        String actor = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<java.util.Map<String, Object>>builder()
                .result(emulationDossierService.applyLeaderComment(r.periodId(), r.departmentId(), r.evaluationIds(), r.comment(), actor)).build();
    }

    @PostMapping("/{id}/archived-files")
    @PreAuthorize("hasAnyRole('TRUONG_KHOA', 'TRUONG_DON_VI')")
    @Operation(summary = "Ghi nhận file bộ hồ sơ đã nộp (Mẫu 7, từng người 01/02, 03, 6) — chỉ thêm, không ghi đè")
    public ApiResponse<java.util.Map<String, String>> addArchivedFiles(@PathVariable String id, @RequestBody java.util.Map<String, String> files) {
        return ApiResponse.<java.util.Map<String, String>>builder().result(emulationDossierService.addArchivedFiles(id, files)).build();
    }

    @PostMapping(value = "/scans", consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'TRUONG_KHOA', 'TRUONG_DON_VI', 'THU_KY')")
    @Operation(summary = "Tải lên bản scan có chữ ký (Tờ trình, Biên bản họp, Báo cáo thành tích tập thể): PDF / JPG / PNG ≤ 10 MB")
    public ApiResponse<java.util.Map<String, String>> uploadScan(@RequestParam("file") org.springframework.web.multipart.MultipartFile file,
                                                                @RequestParam String periodId, @RequestParam String departmentId) {
        access.requireDepartment(departmentId);
        String key = fileStorage.storeDossierScan(file, periodId, departmentId);
        return ApiResponse.<java.util.Map<String, String>>builder()
                .result(java.util.Map.of("objectKey", key, "fileName", fit.iuh.evaluation.storage.EvaluationFileStorage.displayName(key))).build();
    }

    @GetMapping("/scans")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Xem bản scan hồ sơ thi đua (đơn vị đó, TC-HC, Hội đồng trường)")
    public org.springframework.http.ResponseEntity<org.springframework.core.io.Resource> downloadScan(@RequestParam String key) {
        String dept = fit.iuh.evaluation.storage.EvaluationFileStorage.dossierScanDepartment(key);
        if (dept == null) throw new fit.iuh.shared.exception.AppException(fit.iuh.shared.exception.ErrorCode.INVALID_REQUEST, "Đường dẫn tệp không hợp lệ.");
        access.requireDepartment(dept);
        String name = fit.iuh.evaluation.storage.EvaluationFileStorage.displayName(key);
        String lower = name.toLowerCase();
        boolean office = lower.endsWith(".docx") || lower.endsWith(".xlsx");
        var type = lower.endsWith(".pdf") ? org.springframework.http.MediaType.APPLICATION_PDF
                : lower.endsWith(".png") ? org.springframework.http.MediaType.IMAGE_PNG
                : lower.endsWith(".docx") ? org.springframework.http.MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
                : lower.endsWith(".xlsx") ? org.springframework.http.MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                : org.springframework.http.MediaType.IMAGE_JPEG;
        return org.springframework.http.ResponseEntity.ok().contentType(type)
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION, (office ? org.springframework.http.ContentDisposition.attachment() : org.springframework.http.ContentDisposition.inline())
                        .filename(name, java.nio.charset.StandardCharsets.UTF_8).build().toString())
                .body(fileStorage.load(key));
    }
}
