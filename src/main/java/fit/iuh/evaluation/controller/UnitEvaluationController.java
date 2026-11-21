package fit.iuh.evaluation.controller;

import fit.iuh.evaluation.dto.UnitEvaluationRequestDto;
import fit.iuh.evaluation.dto.UnitEvaluationResponseDto;
import fit.iuh.evaluation.dto.UnitPrecheckSummaryDto;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.service.UnitEvaluationService;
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
@RequestMapping("/api/ees/v1/unit-evaluations")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
@Tag(name = "EES - Unit Evaluation (Module 2)", description = "Đánh giá chất lượng tập thể đơn vị (Mẫu 06, Mẫu 07, Mẫu 08)")
public class UnitEvaluationController {

    UnitEvaluationService unitEvaluationService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'TRUONG_KHOA', 'TRUONG_DON_VI', 'QUAN_TRI_VIEN_KHOA', 'THU_KY', 'ADMIN_TCHC', 'TV_HOI_DONG_TRUONG', 'CHU_TICH_HD_TRUONG')")
    @Operation(summary = "Lấy hồ sơ đánh giá chất lượng đơn vị theo đợt và đơn vị")
    public ApiResponse<UnitEvaluationResponseDto> getUnitEvaluation(
            @RequestParam String periodId,
            @RequestParam String departmentId
    ) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<UnitEvaluationResponseDto>builder()
                .result(unitEvaluationService.getUnitEvaluation(periodId, departmentId, actorPersonalId))
                .build();
    }

    @PostMapping("/draft")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'TRUONG_KHOA', 'TRUONG_DON_VI', 'QUAN_TRI_VIEN_KHOA', 'THU_KY')")
    @Operation(summary = "Lưu bản nháp đánh giá đơn vị (Mẫu 06, 07, 08)")
    public ApiResponse<UnitEvaluationResponseDto> saveDraft(@RequestBody @Valid UnitEvaluationRequestDto request) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<UnitEvaluationResponseDto>builder()
                .result(unitEvaluationService.saveDraft(request, actorPersonalId))
                .build();
    }

    @PostMapping("/submit")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'TRUONG_KHOA', 'TRUONG_DON_VI')")
    @Operation(summary = "Trưởng đơn vị nộp chính thức đánh giá chất lượng đơn vị (kiểm tra hạn chót 20/7 và trần kỷ luật)")
    public ApiResponse<UnitEvaluationResponseDto> submitUnitEvaluation(@RequestBody @Valid UnitEvaluationRequestDto request) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<UnitEvaluationResponseDto>builder()
                .result(unitEvaluationService.submitUnitEvaluation(request, actorPersonalId))
                .build();
    }

    @GetMapping("/precheck-summary")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'TRUONG_KHOA', 'TRUONG_DON_VI', 'QUAN_TRI_VIEN_KHOA', 'THU_KY', 'ADMIN_TCHC', 'TV_HOI_DONG_TRUONG', 'CHU_TICH_HD_TRUONG')")
    @Operation(summary = "Xem tổng hợp sơ bộ điều kiện thi đua và kỷ luật của đơn vị")
    public ApiResponse<UnitPrecheckSummaryDto> getUnitPrecheckSummary(
            @RequestParam String periodId,
            @RequestParam String departmentId
    ) {
        return ApiResponse.<UnitPrecheckSummaryDto>builder()
                .result(unitEvaluationService.getUnitPrecheckSummary(periodId, departmentId))
                .build();
    }

    @PostMapping("/{id}/appraise")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Ban TCHC / Ban Giám hiệu thẩm định và cho điểm đánh giá đơn vị")
    public ApiResponse<UnitEvaluationResponseDto> appraiseUnitEvaluation(
            @PathVariable String id,
            @RequestParam Double appraisalScore,
            @RequestParam AnnualEvaluationRating appraisalRating,
            @RequestParam(required = false) String appraisalComment
    ) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<UnitEvaluationResponseDto>builder()
                .result(unitEvaluationService.appraiseUnitEvaluation(id, appraisalScore, appraisalRating, appraisalComment, actorPersonalId))
                .build();
    }

    @PostMapping("/{id}/return")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Trả về hồ sơ đánh giá đơn vị yêu cầu bổ sung/sửa đổi")
    public ApiResponse<UnitEvaluationResponseDto> returnUnitEvaluation(
            @PathVariable String id,
            @RequestParam String reason
    ) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<UnitEvaluationResponseDto>builder()
                .result(unitEvaluationService.returnUnitEvaluation(id, reason, actorPersonalId))
                .build();
    }

    @GetMapping("/by-period")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Lấy toàn bộ hồ sơ đánh giá đơn vị trong đợt")
    public ApiResponse<List<UnitEvaluationResponseDto>> getUnitEvaluationsByPeriod(@RequestParam String periodId) {
        return ApiResponse.<List<UnitEvaluationResponseDto>>builder()
                .result(unitEvaluationService.getUnitEvaluationsByPeriod(periodId))
                .build();
    }
}

