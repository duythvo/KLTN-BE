package fit.iuh.evaluation.seniority.controller;

import fit.iuh.evaluation.seniority.dto.SeniorityCalculationResultDto;
import fit.iuh.evaluation.seniority.dto.ServicePeriodDto;
import fit.iuh.evaluation.seniority.service.SeniorityService;
import fit.iuh.shared.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/ees/v1/seniority")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
@Tag(name = "EES - Seniority & Service Intervals", description = "Tính thâm niên công tác thực tế bằng Interval Union Algorithm (Phase 7)")
public class SeniorityController {

    SeniorityService seniorityService;

    @GetMapping("/{userId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'CHU_TICH_HD_TRUONG', 'TV_HOI_DONG_TRUONG', 'TV_HOI_DONG')")
    @Operation(summary = "Tính thâm niên công tác thực tế bằng thuật toán Interval Union")
    public ApiResponse<SeniorityCalculationResultDto> calculateSeniority(
            @PathVariable String userId,
            @RequestParam(required = false) String calculationDate
    ) {
        LocalDate date = (calculationDate != null && !calculationDate.isBlank()) ? LocalDate.parse(calculationDate) : LocalDate.now();
        return ApiResponse.<SeniorityCalculationResultDto>builder()
                .result(seniorityService.calculateSeniority(userId, date))
                .build();
    }

    @GetMapping("/{userId}/periods")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'CHU_TICH_HD_TRUONG', 'TV_HOI_DONG_TRUONG', 'TV_HOI_DONG')")
    @Operation(summary = "Lấy danh sách các giai đoạn công tác và thời gian ngắt quãng của nhân sự")
    public ApiResponse<List<ServicePeriodDto>> getServicePeriods(@PathVariable String userId) {
        return ApiResponse.<List<ServicePeriodDto>>builder()
                .result(seniorityService.getServicePeriods(userId))
                .build();
    }

    @PostMapping("/periods")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'TRUONG_KHOA')")
    @Operation(summary = "Thêm giai đoạn công tác mới")
    public ApiResponse<ServicePeriodDto> addServicePeriod(@RequestBody ServicePeriodDto dto) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<ServicePeriodDto>builder()
                .result(seniorityService.addServicePeriod(dto, actorId))
                .build();
    }

    @DeleteMapping("/periods/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Xóa giai đoạn công tác")
    public ApiResponse<String> deleteServicePeriod(@PathVariable String id) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        seniorityService.deleteServicePeriod(id, actorId);
        return ApiResponse.<String>builder().result("Đã xóa giai đoạn công tác thành công.").build();
    }

    @PostMapping("/{userId}/seed")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Khởi tạo dữ liệu mẫu thâm niên công tác cho nhân sự")
    public ApiResponse<SeniorityCalculationResultDto> seedSeniority(@PathVariable String userId) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        seniorityService.seedSampleSeniorityData(userId, actorId);
        return ApiResponse.<SeniorityCalculationResultDto>builder()
                .result(seniorityService.calculateSeniority(userId, LocalDate.now()))
                .build();
    }
}
