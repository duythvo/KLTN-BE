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
                        .unitDeadline(period.getUnitDeadline())
                        .endDate(period.getEndDate())
                        .status(period.getStatus())
                        .createdAt(period.getCreatedAt())
                        .build())
                .build();
    }

    @RequestMapping(value = "/{periodId}/status", method = {RequestMethod.PATCH, RequestMethod.PUT})
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'HOI_DONG_THI_DUA_TRUONG', 'TV_HOI_DONG_TRUONG')")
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
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'HOI_DONG_THI_DUA_TRUONG', 'TV_HOI_DONG_TRUONG')")
    @Operation(summary = "Kết thúc sớm một giai đoạn trong đợt đánh giá hoặc chuyển nhanh giai đoạn (cho phép phục vụ kiểm thử và nghiệp vụ thực tế)")
    public ApiResponse<PeriodResponseDto> endStageEarly(
            @PathVariable String periodId,
            @RequestBody(required = false) EndStageEarlyRequestDto request) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<PeriodResponseDto>builder()
                .result(periodService.endStageEarly(periodId, request, actorId))
                .build();
    }

    @PutMapping("/{periodId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'HOI_DONG_THI_DUA_TRUONG', 'TV_HOI_DONG_TRUONG')")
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

