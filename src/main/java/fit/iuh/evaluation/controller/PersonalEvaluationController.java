package fit.iuh.evaluation.controller;

import fit.iuh.evaluation.dto.PartyCellReviewRequestDto;
import fit.iuh.evaluation.dto.PartyCellReviewResponseDto;
import fit.iuh.evaluation.dto.PersonalEvaluationRequestDto;
import fit.iuh.evaluation.dto.PersonalEvaluationResponseDto;
import fit.iuh.evaluation.service.PersonalEvaluationService;
import fit.iuh.evaluation.storage.EvaluationFileStorage;
import fit.iuh.shared.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/ees/v1/personal-evaluations")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
@Tag(name = "EES - Personal Evaluations (Module 1)", description = "Kê khai & Tự đánh giá cá nhân (Mẫu 02, Mẫu 06, Nhập hộ, Chi bộ)")
public class PersonalEvaluationController {

    PersonalEvaluationService evaluationService;
    EvaluationFileStorage fileStorage;

    @GetMapping("/my-dossier")
    @Operation(summary = "Lấy hồ sơ tự đánh giá của cán bộ đăng nhập trong đợt (tự động điền dữ liệu nếu chưa có)")
    public ApiResponse<PersonalEvaluationResponseDto> getMyEvaluation(@RequestParam String periodId) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<PersonalEvaluationResponseDto>builder()
                .result(evaluationService.getMyEvaluation(periodId, actorPersonalId))
                .build();
    }

    @PostMapping("/draft")
    @Operation(summary = "Lưu bản nháp hồ sơ tự đánh giá cá nhân")
    public ApiResponse<PersonalEvaluationResponseDto> saveDraft(@RequestBody @Valid PersonalEvaluationRequestDto request) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<PersonalEvaluationResponseDto>builder()
                .result(evaluationService.saveDraft(request, actorPersonalId))
                .build();
    }

    @PostMapping("/submit")
    @Operation(summary = "Nộp chính thức hồ sơ tự đánh giá (có kiểm tra hạn chót 10/7, scan chữ ký nếu nộp hộ)")
    public ApiResponse<PersonalEvaluationResponseDto> submitEvaluation(@RequestBody @Valid PersonalEvaluationRequestDto request) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<PersonalEvaluationResponseDto>builder()
                .result(evaluationService.submitEvaluation(request, actorPersonalId))
                .build();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Xem chi tiết hồ sơ tự đánh giá theo ID")
    public ApiResponse<PersonalEvaluationResponseDto> getEvaluationById(@PathVariable String id) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<PersonalEvaluationResponseDto>builder()
                .result(evaluationService.getEvaluationById(id, actorPersonalId))
                .build();
    }

    @PostMapping("/party-review")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'BI_THU_CHI_BO', 'CHI_UY_VIEN')")
    @Operation(summary = "Cấp ủy Chi bộ gửi nhận xét đối với cán bộ quản lý là Đảng viên")
    public ApiResponse<PartyCellReviewResponseDto> submitPartyCellReview(@RequestBody @Valid PartyCellReviewRequestDto request) {
        String reviewerPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<PartyCellReviewResponseDto>builder()
                .result(evaluationService.submitPartyCellReview(request, reviewerPersonalId))
                .build();
    }

    @PostMapping("/{id}/return")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'TRUONG_KHOA', 'TRUONG_DON_VI', 'BI_THU_CHI_BO', 'CHI_UY_VIEN')")
    @Operation(summary = "Trả về hồ sơ yêu cầu cán bộ chỉnh sửa lại (phạm vi toàn trường / đơn vị / chi bộ; trưởng đơn vị tự trả về hồ sơ của mình)")
    public ApiResponse<PersonalEvaluationResponseDto> returnEvaluation(
            @PathVariable String id,
            @RequestParam String reason) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<PersonalEvaluationResponseDto>builder()
                .result(evaluationService.returnEvaluation(id, reason, actorPersonalId))
                .build();
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'TRUONG_KHOA', 'TRUONG_DON_VI')")
    @Operation(summary = "Trưởng đơn vị duyệt hồ sơ — hồ sơ vào danh sách bình xét thi đua cá nhân (Đảng viên cần nhận xét chi bộ trước)")
    public ApiResponse<PersonalEvaluationResponseDto> approveEvaluation(@PathVariable String id) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<PersonalEvaluationResponseDto>builder()
                .result(evaluationService.approveEvaluation(id, actorPersonalId))
                .build();
    }

    @PostMapping("/approve-batch")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'TRUONG_KHOA', 'TRUONG_DON_VI')")
    @Operation(summary = "Duyệt hàng loạt hồ sơ; hồ sơ không duyệt được bị bỏ qua kèm lý do")
    public ApiResponse<fit.iuh.evaluation.dto.ApproveBatchResultDto> approveEvaluations(@RequestBody List<String> evaluationIds) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<fit.iuh.evaluation.dto.ApproveBatchResultDto>builder()
                .result(evaluationService.approveEvaluations(evaluationIds, actorPersonalId))
                .build();
    }

    @GetMapping("/department/{departmentId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'TRUONG_KHOA', 'TRUONG_DON_VI', 'ADMIN_TCHC', 'THU_KY', 'QUAN_TRI_VIEN_KHOA', 'TV_HOI_DONG_TRUONG', 'CHU_TICH_HD_TRUONG')")
    @Operation(summary = "Lấy danh sách hồ sơ tự đánh giá của toàn bộ cán bộ trong đơn vị")
    public ApiResponse<List<PersonalEvaluationResponseDto>> getEvaluationsByDepartment(
            @PathVariable String departmentId,
            @RequestParam String periodId) {
        return ApiResponse.<List<PersonalEvaluationResponseDto>>builder()
                .result(evaluationService.getEvaluationsByDepartment(periodId, departmentId,
                        SecurityContextHolder.getContext().getAuthentication().getName()))
                .build();
    }

    @GetMapping("/party-cell/{partyCellId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'BI_THU_CHI_BO', 'CHI_UY_VIEN')")
    @Operation(summary = "Danh sách viên chức quản lý là Đảng viên thuộc chi bộ của người đăng nhập (toàn trường: chọn chi bộ hoặc ALL)")
    public ApiResponse<List<PersonalEvaluationResponseDto>> getEvaluationsForPartyCell(
            @PathVariable String partyCellId,
            @RequestParam String periodId) {
        return ApiResponse.<List<PersonalEvaluationResponseDto>>builder()
                .result(evaluationService.getEvaluationsForPartyCell(periodId, partyCellId,
                        SecurityContextHolder.getContext().getAuthentication().getName()))
                .build();
    }

    // ---- Bản scan chữ ký nộp hộ (MinIO) ----

    @PostMapping(value = "/proxy-signature", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'TRUONG_KHOA', 'TRUONG_DON_VI', 'QUAN_TRI_VIEN_KHOA', 'THU_KY')")
    @Operation(summary = "Tải lên bản scan chữ ký / văn bản đồng ý khi nộp hộ (PDF, JPG, PNG ≤ 10 MB); trả về object key để gửi kèm khi nộp")
    public ApiResponse<Map<String, String>> uploadProxySignature(@RequestParam("file") MultipartFile file,
                                                                 @RequestParam("periodId") String periodId) {
        String key = fileStorage.storeProxySignature(file, periodId);
        return ApiResponse.<Map<String, String>>builder()
                .result(Map.of("objectKey", key, "fileName", EvaluationFileStorage.displayName(key)))
                .build();
    }

    @GetMapping("/{id}/proxy-signature")
    @Operation(summary = "Tải bản scan chữ ký nộp hộ của hồ sơ (chủ hồ sơ, người nộp hộ, vai trò duyệt hồ sơ)")
    public ResponseEntity<Resource> downloadProxySignature(@PathVariable String id) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        String key = evaluationService.getProxySignatureKey(id, actorPersonalId);
        String name = EvaluationFileStorage.displayName(key);
        String lower = name.toLowerCase();
        MediaType type = lower.endsWith(".pdf") ? MediaType.APPLICATION_PDF
                : lower.endsWith(".png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok()
                .contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(name, StandardCharsets.UTF_8).build().toString())
                .body(fileStorage.load(key));
    }
}
