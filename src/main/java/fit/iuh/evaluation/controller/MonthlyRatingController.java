package fit.iuh.evaluation.controller;

import fit.iuh.evaluation.dto.MonthlyRatingImportResultDto;
import fit.iuh.evaluation.dto.MonthlyRatingRequestDto;
import fit.iuh.evaluation.dto.MonthlyRatingResponseDto;
import fit.iuh.evaluation.service.MonthlyRatingService;
import fit.iuh.shared.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/ees/v1/monthly-ratings")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
@Tag(name = "EES - Monthly Ratings", description = "Quản lý dữ liệu xếp loại thi đua hàng tháng")
public class MonthlyRatingController {

    MonthlyRatingService monthlyRatingService;

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Import dữ liệu xếp loại tháng từ file Excel (.xlsx, .xls)")
    public ApiResponse<MonthlyRatingImportResultDto> importMonthlyRatings(
            @RequestParam("file") MultipartFile file,
            @RequestParam("periodId") String periodId) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        MonthlyRatingImportResultDto result = monthlyRatingService.importRatingsFromExcel(file, periodId, actorId);
        return ApiResponse.<MonthlyRatingImportResultDto>builder()
                .result(result)
                .build();
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Lấy danh sách xếp loại tháng theo đợt đánh giá và (tùy chọn) người dùng")
    public ApiResponse<List<MonthlyRatingResponseDto>> getRatings(
            @RequestParam String periodId,
            @RequestParam(required = false) String userId) {
        List<MonthlyRatingResponseDto> ratings;
        if (userId != null && !userId.isBlank()) {
            ratings = monthlyRatingService.getRatingsByPeriodAndUser(periodId, userId);
        } else {
            ratings = monthlyRatingService.getRatingsByPeriod(periodId);
        }
        return ApiResponse.<List<MonthlyRatingResponseDto>>builder()
                .result(ratings)
                .build();
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Lưu hoặc cập nhật xếp loại tháng thủ công")
    public ApiResponse<MonthlyRatingResponseDto> saveRating(@RequestBody @Valid MonthlyRatingRequestDto request) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<MonthlyRatingResponseDto>builder()
                .result(monthlyRatingService.saveRating(request, actorId))
                .build();
    }
}

