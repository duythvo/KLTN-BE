package fit.iuh.evaluation.controller;

import fit.iuh.evaluation.dto.MonthlyRatingBatchDto;
import fit.iuh.evaluation.dto.MonthlyRatingImportResultDto;
import fit.iuh.evaluation.dto.MonthlyRatingRequestDto;
import fit.iuh.evaluation.dto.MonthlyRatingResponseDto;
import fit.iuh.evaluation.service.MonthlyRatingService;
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

import java.util.List;
import java.util.Map;

/**
 * Điểm xếp loại thi đua hàng tháng. Thư ký / Quản trị viên Khoa nạp cho đơn vị mình (chờ duyệt);
 * Phòng TC-HC duyệt, ban hành và nạp toàn trường. Phạm vi theo đơn vị được kiểm tra trong service.
 */
@RestController
@RequestMapping("/api/ees/v1/monthly-ratings")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
@Tag(name = "EES - Monthly Ratings", description = "Quản lý dữ liệu xếp loại thi đua hàng tháng")
public class MonthlyRatingController {

    private static final String SCHOOL = "hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC')";
    private static final String SCHOOL_OR_UNIT = "hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'ADMIN_TCHC', 'THU_KY', 'QUAN_TRI_VIEN_KHOA')";

    MonthlyRatingService monthlyRatingService;
    EvaluationFileStorage fileStorage;

    private static String actor() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(SCHOOL_OR_UNIT)
    @Operation(summary = "Nạp điểm tháng từ Excel: Thư ký Khoa → lô chờ TC-HC duyệt; TC-HC → ban hành ngay")
    public ApiResponse<MonthlyRatingImportResultDto> importMonthlyRatings(
            @RequestParam("file") MultipartFile file,
            @RequestParam("periodId") String periodId,
            @RequestParam(value = "allowAfterFreeze", defaultValue = "false") boolean allowAfterFreeze) {
        return ApiResponse.<MonthlyRatingImportResultDto>builder()
                .result(monthlyRatingService.importRatingsFromExcel(file, periodId, actor(), allowAfterFreeze))
                .build();
    }

    @GetMapping
    @PreAuthorize(SCHOOL_OR_UNIT)
    @Operation(summary = "Điểm tháng đã ban hành theo đợt (Thư ký Khoa chỉ thấy đơn vị mình)")
    public ApiResponse<List<MonthlyRatingResponseDto>> getRatings(
            @RequestParam String periodId,
            @RequestParam(required = false) String userId) {
        List<MonthlyRatingResponseDto> ratings = (userId != null && !userId.isBlank())
                ? monthlyRatingService.getRatingsByPeriodAndUser(periodId, userId)
                : monthlyRatingService.getRatingsByPeriod(periodId);
        return ApiResponse.<List<MonthlyRatingResponseDto>>builder().result(ratings).build();
    }

    @PostMapping
    @PreAuthorize(SCHOOL)
    @Operation(summary = "TC-HC sửa tay một điểm tháng chính thức")
    public ApiResponse<MonthlyRatingResponseDto> saveRating(@RequestBody @Valid MonthlyRatingRequestDto request,
            @RequestParam(value = "allowAfterFreeze", defaultValue = "false") boolean allowAfterFreeze) {
        return ApiResponse.<MonthlyRatingResponseDto>builder()
                .result(monthlyRatingService.saveRating(request, actor(), allowAfterFreeze))
                .build();
    }

    @GetMapping("/template")
    @PreAuthorize(SCHOOL_OR_UNIT)
    @Operation(summary = "Tải file mẫu nhập điểm tháng, điền sẵn cán bộ của đơn vị (mẫu gốc trên MinIO: " + EvaluationFileStorage.MONTHLY_TEMPLATE_KEY + ")")
    public ResponseEntity<Resource> downloadTemplate() throws java.io.IOException {
        byte[] file;
        try (var base = fileStorage.monthlyRatingTemplate().getInputStream()) {
            file = monthlyRatingService.templateForCurrentUser(base);
        }
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename("danh_gia_thang_chuan.xlsx").build().toString())
                .body(new org.springframework.core.io.ByteArrayResource(file));
    }

    // ---- Lô nạp điểm ----

    @GetMapping("/batches")
    @PreAuthorize(SCHOOL_OR_UNIT)
    @Operation(summary = "Danh sách lô nạp điểm của đợt (Thư ký Khoa chỉ thấy đơn vị mình)")
    public ApiResponse<List<MonthlyRatingBatchDto>> listBatches(@RequestParam String periodId) {
        return ApiResponse.<List<MonthlyRatingBatchDto>>builder().result(monthlyRatingService.listBatches(periodId)).build();
    }

    @GetMapping("/batches/{batchId}")
    @PreAuthorize(SCHOOL_OR_UNIT)
    @Operation(summary = "Chi tiết một lô (xem trước điểm trước khi ban hành)")
    public ApiResponse<MonthlyRatingBatchDto> getBatch(@PathVariable String batchId) {
        return ApiResponse.<MonthlyRatingBatchDto>builder().result(monthlyRatingService.getBatch(batchId)).build();
    }

    @PostMapping("/batches/{batchId}/publish")
    @PreAuthorize(SCHOOL)
    @Operation(summary = "TC-HC ban hành lô: chép điểm vào bảng chính thức")
    public ApiResponse<MonthlyRatingBatchDto> publishBatch(@PathVariable String batchId,
            @RequestParam(value = "allowAfterFreeze", defaultValue = "false") boolean allowAfterFreeze) {
        return ApiResponse.<MonthlyRatingBatchDto>builder().result(monthlyRatingService.publishBatch(batchId, actor(), allowAfterFreeze)).build();
    }

    @PostMapping("/batches/{batchId}/reject")
    @PreAuthorize(SCHOOL)
    @Operation(summary = "TC-HC trả lại lô kèm lý do")
    public ApiResponse<MonthlyRatingBatchDto> rejectBatch(@PathVariable String batchId, @RequestBody Map<String, String> body) {
        return ApiResponse.<MonthlyRatingBatchDto>builder()
                .result(monthlyRatingService.rejectBatch(batchId, body != null ? body.get("reason") : null, actor()))
                .build();
    }
}
