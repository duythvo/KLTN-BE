package fit.iuh.evaluation.controller;

import fit.iuh.evaluation.dto.CreatePeriodRequest;
import fit.iuh.evaluation.dto.EndStageEarlyRequestDto;
import fit.iuh.evaluation.dto.PeriodResponseDto;
import fit.iuh.evaluation.dto.UpdatePeriodRequestDto;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.service.EvaluationPeriodService;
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
@RequestMapping("/api/ees/v1/periods")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
@Tag(name = "EES - Evaluation Periods", description = "Quản lý đợt đánh giá thi đua")
public class EvaluationPeriodController {

    EvaluationPeriodService periodService;
    fit.iuh.evaluation.policy.EvaluationAccessPolicy accessPolicy;
    fit.iuh.evaluation.service.WorkflowProgressService workflowProgressService;
    org.springframework.core.env.Environment env;

    @GetMapping("/{periodId}/workflow-progress")
    @Operation(summary = "Trang lộ trình: các bước bắt buộc của người đang đăng nhập đã hoàn thành (mã bước → true/false)")
    public ApiResponse<java.util.Map<String, Boolean>> workflowProgress(@PathVariable String periodId) {
        return ApiResponse.<java.util.Map<String, Boolean>>builder()
                .result(workflowProgressService.progress(periodId))
                .build();
    }

    fit.iuh.evaluation.service.EvaluationDashboardService dashboardService;

    @GetMapping("/{periodId}/statistics")
    @Operation(summary = "Tổng quan: số liệu hồ sơ của đợt (toàn trường lọc theo đơn vị; lãnh đạo khoa chỉ đơn vị mình)")
    public ApiResponse<fit.iuh.evaluation.service.EvaluationDashboardService.Statistics> statistics(
            @PathVariable String periodId, @RequestParam(required = false) String departmentId) {
        return ApiResponse.<fit.iuh.evaluation.service.EvaluationDashboardService.Statistics>builder()
                .result(dashboardService.statistics(periodId, departmentId))
                .build();
    }

    @GetMapping("/{periodId}/party-statistics")
    @Operation(summary = "Tổng quan Chi bộ: Đảng viên quản lý cần nhận xét (Mẫu 03) và đã nhận xét chưa")
    public ApiResponse<List<fit.iuh.evaluation.service.EvaluationDashboardService.PartyRow>> partyStatistics(@PathVariable String periodId) {
        return ApiResponse.<List<fit.iuh.evaluation.service.EvaluationDashboardService.PartyRow>>builder()
                .result(dashboardService.party(periodId))
                .build();
    }

    @GetMapping("/{periodId}/my-journey")
    @Operation(summary = "Hồ sơ của tôi: kết quả các vòng bỏ phiếu, hồ sơ khoa lên trường, Hội đồng trường, quyết định")
    public ApiResponse<fit.iuh.evaluation.service.WorkflowProgressService.Journey> myJourney(@PathVariable String periodId) {
        return ApiResponse.<fit.iuh.evaluation.service.WorkflowProgressService.Journey>builder()
                .result(workflowProgressService.journey(periodId))
                .build();
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Tạo mới đợt đánh giá thi đua")
    public ApiResponse<PeriodResponseDto> createPeriod(@RequestBody @Valid CreatePeriodRequest request) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<PeriodResponseDto>builder()
                .result(periodService.createPeriod(request, actorId))
                .build();
    }

    @GetMapping
    @Operation(summary = "Lấy danh sách tất cả các đợt đánh giá")
    public ApiResponse<List<PeriodResponseDto>> getAllPeriods() {
        return ApiResponse.<List<PeriodResponseDto>>builder()
                .result(periodService.getAllPeriods())
                .build();
    }

    @GetMapping("/page")
    @Operation(summary = "Danh sách đợt đánh giá có tìm kiếm, lọc trạng thái và phân trang (mới nhất trước)")
    public ApiResponse<fit.iuh.shared.dto.response.PageResponse<PeriodResponseDto>> searchPeriods(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) fit.iuh.evaluation.entity.enums.PeriodStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.<fit.iuh.shared.dto.response.PageResponse<PeriodResponseDto>>builder()
                .result(periodService.searchPeriods(keyword, status, page, size))
                .build();
    }

    @GetMapping("/active")
    @Operation(summary = "Lấy thông tin đợt đánh giá hiện hành (OPEN)")
    public ApiResponse<PeriodResponseDto> getActivePeriod() {
        var period = periodService.getActivePeriod();
        return ApiResponse.<PeriodResponseDto>builder()
                .result(PeriodResponseDto.builder()
                        .id(period.getId())
                        .academicYear(period.getAcademicYear())
                        .name(period.getName())
                        .startDate(period.getStartDate())
                        .personalDeadline(period.getPersonalDeadline())
                        .reviewDeadline(fit.iuh.evaluation.policy.DossierWindowPolicy.reviewDeadline(period))
                        .unitDeadline(period.getUnitDeadline())
                        .endDate(period.getEndDate())
                        .status(period.getStatus())
                        .createdAt(period.getCreatedAt())
                        .build())
                .build();
    }

    @RequestMapping(value = "/{periodId}/status", method = {RequestMethod.PATCH, RequestMethod.PUT})
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Cập nhật trạng thái đợt đánh giá")
    public ApiResponse<PeriodResponseDto> updateStatus(
            @PathVariable String periodId,
            @RequestParam PeriodStatus status) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<PeriodResponseDto>builder()
                .result(periodService.updatePeriodStatus(periodId, status, actorId))
                .build();
    }

    @PostMapping("/{periodId}/end-stage-early")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Kết thúc sớm một giai đoạn trong đợt đánh giá hoặc chuyển nhanh giai đoạn (cho phép phục vụ kiểm thử và nghiệp vụ thực tế)")
    public ApiResponse<PeriodResponseDto> endStageEarly(
            @PathVariable String periodId,
            @RequestBody(required = false) EndStageEarlyRequestDto request) {
        // công cụ kiểm thử: chỉ khi bật APP_TEST_TOOLS_ENABLED
        if (!env.getProperty("app.test-tools.enabled", Boolean.class, false))
            throw new fit.iuh.shared.exception.AppException(fit.iuh.shared.exception.ErrorCode.UNAUTHORIZED, "Công cụ kiểm thử đang tắt.");
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<PeriodResponseDto>builder()
                .result(periodService.endStageEarly(periodId, request, actorId))
                .build();
    }

    @GetMapping("/readiness")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Cảnh báo trước khi phát hành: đơn vị chưa có trưởng đơn vị, Đảng viên quản lý chưa có người nhận xét chi bộ")
    public ApiResponse<java.util.List<String>> readiness() {
        return ApiResponse.<java.util.List<String>>builder().result(accessPolicy.approvalGaps()).build();
    }

    @PutMapping("/{periodId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Cập nhật thông tin và các mốc thời hạn của đợt đánh giá")
    public ApiResponse<PeriodResponseDto> updatePeriod(
            @PathVariable String periodId,
            @RequestBody @Valid UpdatePeriodRequestDto request) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<PeriodResponseDto>builder()
                .result(periodService.updatePeriod(periodId, request, actorId))
                .build();
    }

}
