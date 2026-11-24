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
    fit.iuh.evaluation.service.SchoolReviewService schoolReview;

    // ── PHASE-15 ①: thẩm định từng khoa — cá nhân, mục IV Mẫu 01/02 ──
    private static final String SCHOOL_ROLES = "hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'TV_HOI_DONG_TRUONG', 'CHU_TICH_HD_TRUONG')";

    @GetMapping("/school-review/progress")
    @PreAuthorize(SCHOOL_ROLES)
    @Operation(summary = "Tiến độ thẩm định từng đơn vị (kể cả đơn vị chưa nộp): mục IV, hồ sơ CSTĐCS đã xem, tập thể")
    public ApiResponse<java.util.List<fit.iuh.evaluation.service.SchoolReviewService.UnitProgress>> schoolProgress(@RequestParam String periodId) {
        return ApiResponse.<java.util.List<fit.iuh.evaluation.service.SchoolReviewService.UnitProgress>>builder().result(schoolReview.progress(periodId)).build();
    }

    @GetMapping("/dossiers/{dossierId}/people")
    @PreAuthorize(SCHOOL_ROLES)
    @Operation(summary = "Cá nhân trong hồ sơ khoa: kiểm tra tiêu chuẩn, nhóm CSTĐCS A/B, mục IV Mẫu 01/02")
    public ApiResponse<java.util.Map<String, Object>> people(@PathVariable String dossierId) {
        return ApiResponse.<java.util.Map<String, Object>>builder().result(schoolReview.get(dossierId)).build();
    }

    @PutMapping("/school-review")
    @PreAuthorize(SCHOOL_ROLES)
    @Operation(summary = "Mục IV Mẫu 01/02 hàng loạt: nhận xét và/hoặc xếp loại của Nhà trường cho N người")
    public ApiResponse<java.util.Map<String, Object>> applySchoolReview(@RequestBody fit.iuh.evaluation.service.SchoolReviewService.ApplyRequest request) {
        return ApiResponse.<java.util.Map<String, Object>>builder().result(schoolReview.apply(request)).build();
    }

    public record ReviewedRequest(String dossierId, String evaluationId, boolean reviewed) {}

    @GetMapping("/dossiers/{dossierId}/collective")
    @PreAuthorize(SCHOOL_ROLES)
    @Operation(summary = "Tập thể: Mẫu 07 (điểm khoa + điểm Nhà trường), xếp loại, danh hiệu tập thể, Mẫu 4/5")
    public ApiResponse<java.util.Map<String, Object>> collective(@PathVariable String dossierId) {
        return ApiResponse.<java.util.Map<String, Object>>builder().result(schoolReview.getCollective(dossierId)).build();
    }

    @PutMapping("/dossiers/collective")
    @PreAuthorize(SCHOOL_ROLES)
    @Operation(summary = "Lưu nháp Mẫu 07 của Nhà trường, xếp loại đơn vị và danh hiệu tập thể")
    public ApiResponse<java.util.Map<String, Object>> saveCollective(@RequestBody fit.iuh.evaluation.service.SchoolReviewService.CollectiveRequest r) {
        return ApiResponse.<java.util.Map<String, Object>>builder().result(schoolReview.saveCollective(r)).build();
    }

    @GetMapping("/dossiers/{dossierId}/missing")
    @PreAuthorize(SCHOOL_ROLES)
    @Operation(summary = "Việc còn thiếu trước khi Thông qua hồ sơ khoa")
    public ApiResponse<List<String>> missing(@PathVariable String dossierId) {
        return ApiResponse.<List<String>>builder().result(schoolReview.missing(dossierId)).build();
    }

    public record ConcludeRequest(String dossierId, boolean approve, String reason) {}

    @GetMapping("/school-vote/pool")
    @PreAuthorize(SCHOOL_ROLES)
    @Operation(summary = "Hội đồng trường: LĐTT toàn trường, trần 20%, số suất thêm và ứng viên nhóm B")
    public ApiResponse<fit.iuh.evaluation.service.SchoolReviewService.Pool> schoolVotePool(@RequestParam String periodId) {
        return ApiResponse.<fit.iuh.evaluation.service.SchoolReviewService.Pool>builder().result(schoolReview.pool(periodId)).build();
    }

    @PostMapping("/dossiers/conclude")
    @PreAuthorize(SCHOOL_ROLES)
    @Operation(summary = "Thông qua hoặc Trả về cả hồ sơ khoa")
    public ApiResponse<java.util.Map<String, Object>> conclude(@RequestBody ConcludeRequest r) {
        return ApiResponse.<java.util.Map<String, Object>>builder().result(schoolReview.conclude(r.dossierId(), r.approve(), r.reason())).build();
    }

    @PutMapping("/school-review/reviewed")
    @PreAuthorize(SCHOOL_ROLES)
    @Operation(summary = "Đánh dấu Nhà trường đã xem hồ sơ của một cá nhân")
    public ApiResponse<java.util.Map<String, Object>> markReviewed(@RequestBody ReviewedRequest r) {
        return ApiResponse.<java.util.Map<String, Object>>builder().result(schoolReview.markReviewed(r.dossierId(), r.evaluationId(), r.reviewed())).build();
    }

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

    @GetMapping("/final-list")
    @PreAuthorize(SCHOOL_ROLES)
    @Operation(summary = "PHASE-15 ③: danh sách chốt (LĐTT, CSTĐCS, tập thể) và kết quả Hội đồng trường")
    public ApiResponse<java.util.Map<String, Object>> finalList(@RequestParam String periodId) {
        return ApiResponse.<java.util.Map<String, Object>>builder().result(schoolReview.finalList(periodId)).build();
    }

    @PostMapping("/decision")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'CHU_TICH_HD_TRUONG')") // chế độ đơn giản: TC-HC ghi nhận QĐ
    @Operation(summary = "PHASE-15 ④: Chủ tịch Hội đồng trường ký & ban hành quyết định (chữ ký Profile)")
    public ApiResponse<java.util.Map<String, Object>> issueDecision(@RequestBody fit.iuh.evaluation.service.SchoolReviewService.IssueRequest request) {
        return ApiResponse.<java.util.Map<String, Object>>builder().result(schoolReview.issue(request)).build();
    }

    @GetMapping("/decision")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Quyết định đã ban hành của đợt (null nếu chưa) — kèm chữ ký để điền mục IV / Mẫu 07")
    public ApiResponse<java.util.Map<String, Object>> getDecision(@RequestParam String periodId) {
        return ApiResponse.<java.util.Map<String, Object>>builder().result(schoolReview.decision(periodId)).build();
    }
}

