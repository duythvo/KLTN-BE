package fit.iuh.evaluation.controller;

import fit.iuh.evaluation.dto.*;
import fit.iuh.evaluation.service.CouncilAppraisalService;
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
@RequestMapping("/api/ees/v1/council")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
@Tag(name = "EES - Council Appraisal & Decision", description = "Hội đồng cấp Trường - Thẩm định toàn trường & Ban hành quyết định thi đua (Module 4)")
public class CouncilAppraisalController {

    CouncilAppraisalService appraisalService;

    @GetMapping("/appraisal-summary")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'TV_HOI_DONG_TRUONG', 'CHU_TICH_HD_TRUONG')")
    @Operation(summary = "Lấy bảng tổng hợp thẩm định toàn trường & kiểm soát trần 20% CSTĐCS (Chức năng 4.1)")
    public ApiResponse<CouncilAppraisalSummaryDto> getAppraisalSummary(@RequestParam String periodId) {
        CouncilAppraisalSummaryDto summary = appraisalService.getAppraisalSummary(periodId);
        return ApiResponse.<CouncilAppraisalSummaryDto>builder()
                .result(summary)
                .build();
    }

    @PostMapping("/review")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'TV_HOI_DONG_TRUONG', 'CHU_TICH_HD_TRUONG')")
    @Operation(summary = "Thẩm định cuốn chiếu hồ sơ thi đua của đơn vị (Duyệt, Trả về, Chấp thuận đặc cách)")
    public ApiResponse<CouncilReviewResponseDto> reviewDossier(@Valid @RequestBody CouncilReviewRequestDto request) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        CouncilReviewResponseDto result = appraisalService.reviewDossier(request, actorPersonalId);
        return ApiResponse.<CouncilReviewResponseDto>builder()
                .result(result)
                .build();
    }

    @PostMapping("/paper-ballot")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'TV_HOI_DONG_TRUONG', 'CHU_TICH_HD_TRUONG')")
    @Operation(summary = "Nhập kết quả bỏ phiếu giấy của Hội đồng Thi đua cấp Trường (Paper Ballot Fallback)")
    public ApiResponse<List<PaperBallotResultDto>> recordPaperBallotResults(
            @RequestParam String periodId,
            @RequestBody List<PaperBallotResultDto> items) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        List<PaperBallotResultDto> result = appraisalService.recordPaperBallotResults(periodId, items, actorPersonalId);
        return ApiResponse.<List<PaperBallotResultDto>>builder()
                .result(result)
                .build();
    }

    @GetMapping("/paper-ballot")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'TV_HOI_DONG_TRUONG', 'CHU_TICH_HD_TRUONG')")
    @Operation(summary = "Lấy danh sách kết quả bỏ phiếu giấy của Hội đồng")
    public ApiResponse<List<PaperBallotResultDto>> getPaperBallotResults(@RequestParam String periodId) {
        List<PaperBallotResultDto> result = appraisalService.getPaperBallotResults(periodId);
        return ApiResponse.<List<PaperBallotResultDto>>builder()
                .result(result)
                .build();
    }

    @PostMapping("/decision")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'CHU_TICH_HD_TRUONG')")
    @Operation(summary = "Ban hành Quyết định khen thưởng năm học & công bố kết quả toàn trường (Chức năng 4.2)")
    public ApiResponse<EmulationDecisionResponseDto> issueDecision(@Valid @RequestBody EmulationDecisionRequestDto request) {
        String actorPersonalId = SecurityContextHolder.getContext().getAuthentication().getName();
        EmulationDecisionResponseDto result = appraisalService.issueEmulationDecision(request, actorPersonalId);
        return ApiResponse.<EmulationDecisionResponseDto>builder()
                .result(result)
                .build();
    }

    @GetMapping("/decision")
    @Operation(summary = "Xem Quyết định khen thưởng và danh sách trúng danh hiệu của đợt đánh giá")
    public ApiResponse<EmulationDecisionResponseDto> getDecision(@RequestParam String periodId) {
        EmulationDecisionResponseDto result = appraisalService.getEmulationDecision(periodId);
        return ApiResponse.<EmulationDecisionResponseDto>builder()
                .result(result)
                .build();
    }
}

