package fit.iuh.evaluation.seniority.controller;

import fit.iuh.evaluation.seniority.dto.AdvancedAwardCheckResultDto;
import fit.iuh.evaluation.seniority.dto.HistoricalAwardDto;
import fit.iuh.evaluation.seniority.service.AdvancedAwardService;
import fit.iuh.shared.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/ees/v1/advanced-awards")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
@Tag(name = "EES - Advanced Awards Evaluation", description = "Thẩm định danh hiệu Cấp cao (Mẫu 7-17) theo CV 882 (Phase 7)")
public class AdvancedAwardController {

    AdvancedAwardService advancedAwardService;

    @GetMapping("/check/{userId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'CHU_TICH_HD_TRUONG', 'TV_HOI_DONG_TRUONG', 'TV_HOI_DONG')")
    @Operation(summary = "Thẩm định điều kiện các danh hiệu cấp cao dựa trên chuỗi thành tích nhiều năm")
    public ApiResponse<AdvancedAwardCheckResultDto> checkAdvancedAwards(
            @PathVariable String userId,
            @RequestParam(required = false, defaultValue = "2026-2027") String academicYear
    ) {
        return ApiResponse.<AdvancedAwardCheckResultDto>builder()
                .result(advancedAwardService.evaluateAdvancedAwards(userId, academicYear))
                .build();
    }

    @GetMapping("/candidates")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'CHU_TICH_HD_TRUONG', 'TV_HOI_DONG_TRUONG', 'TV_HOI_DONG')")
    @Operation(summary = "Lấy danh sách các ứng viên đủ điều kiện đề xuất danh hiệu cấp cao trong năm học")
    public ApiResponse<List<AdvancedAwardCheckResultDto>> getAllEligibleCandidates(
            @RequestParam(required = false, defaultValue = "2026-2027") String academicYear
    ) {
        return ApiResponse.<List<AdvancedAwardCheckResultDto>>builder()
                .result(advancedAwardService.getAllEligibleCandidates(academicYear))
                .build();
    }

    @GetMapping("/{userId}/history")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'CHU_TICH_HD_TRUONG', 'TV_HOI_DONG_TRUONG', 'TV_HOI_DONG')")
    @Operation(summary = "Lấy danh sách lịch sử khen thưởng các năm trước của nhân sự")
    public ApiResponse<List<HistoricalAwardDto>> getHistoricalAwards(@PathVariable String userId) {
        return ApiResponse.<List<HistoricalAwardDto>>builder()
                .result(advancedAwardService.getHistoricalAwards(userId))
                .build();
    }

    @PostMapping("/history")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Thêm bản ghi khen thưởng lịch sử")
    public ApiResponse<HistoricalAwardDto> addHistoricalAward(@RequestBody HistoricalAwardDto dto) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        return ApiResponse.<HistoricalAwardDto>builder()
                .result(advancedAwardService.addHistoricalAward(dto, actorId))
                .build();
    }

    @DeleteMapping("/history/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Xóa bản ghi khen thưởng lịch sử")
    public ApiResponse<String> deleteHistoricalAward(@PathVariable String id) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        advancedAwardService.deleteHistoricalAward(id, actorId);
        return ApiResponse.<String>builder().result("Đã xóa bản ghi khen thưởng thành công.").build();
    }

    @PostMapping("/{userId}/seed")
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')")
    @Operation(summary = "Khởi tạo dữ liệu mẫu thành tích 5 năm liên tục cho nhân sự")
    public ApiResponse<AdvancedAwardCheckResultDto> seedHistoricalAwards(
            @PathVariable String userId,
            @RequestParam(required = false, defaultValue = "2026-2027") String academicYear
    ) {
        String actorId = SecurityContextHolder.getContext().getAuthentication().getName();
        advancedAwardService.seedSampleHistoricalAwards(userId, actorId);
        return ApiResponse.<AdvancedAwardCheckResultDto>builder()
                .result(advancedAwardService.evaluateAdvancedAwards(userId, academicYear))
                .build();
    }
}

