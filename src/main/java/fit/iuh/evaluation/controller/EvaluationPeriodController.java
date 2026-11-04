package fit.iuh.evaluation.controller;

import fit.iuh.evaluation.dto.CreatePeriodRequest;
import fit.iuh.evaluation.dto.PeriodResponseDto;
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
}

