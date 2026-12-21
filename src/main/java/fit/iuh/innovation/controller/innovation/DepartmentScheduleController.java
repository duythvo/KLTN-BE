package fit.iuh.innovation.controller.innovation;

import fit.iuh.innovation.service.innovation.DepartmentScheduleService;
import fit.iuh.shared.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * Lịch con cấp khoa của một đợt: Nộp ở khoa → Chấm ở khoa; chuyển giai đoạn, gia hạn, kết thúc
 * chấm.
 */
@RestController
@RequestMapping("/api/innovation-rounds/{roundId}/department-schedules")
@RequiredArgsConstructor
public class DepartmentScheduleController {
    private final DepartmentScheduleService service;
    private final fit.iuh.innovation.service.innovation.support.PhaseChangeNotifier phaseNotifier;

    /** Sửa lịch rồi báo người trong khoa nếu ngày thật sự đổi. */
    private <T> T notified(String roundId, java.util.function.Supplier<T> action) {
        var before = phaseNotifier.snapshot(roundId);
        T result = action.get();
        phaseNotifier.notifyIfChanged(before);
        return result;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA')")
    @Operation(
            summary = "Lịch các khoa trong đợt",
            description = "QLKH/Admin: mọi khoa; quản trị khoa: khoa mình.")
    public ApiResponse<List<DepartmentScheduleService.View>> list(@PathVariable String roundId) {
        return ApiResponse.<List<DepartmentScheduleService.View>>builder()
                .result(service.list(roundId))
                .build();
    }

    @GetMapping("/{departmentId}")
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA')")
    public ApiResponse<DepartmentScheduleService.View> get(
            @PathVariable String roundId, @PathVariable String departmentId) {
        return ApiResponse.<DepartmentScheduleService.View>builder()
                .result(service.get(roundId, departmentId))
                .build();
    }

    @PutMapping("/{departmentId}")
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA')")
    @Operation(
            summary = "Đặt lịch khoa",
            description =
                    "Nộp ở khoa → Chấm ở khoa, nằm trong khung đợt (đầu giai đoạn Nộp → hết Chấm cấp Khoa).")
    public ApiResponse<DepartmentScheduleService.View> save(
            @PathVariable String roundId,
            @PathVariable String departmentId,
            @RequestBody DepartmentScheduleService.Request request) {
        return ApiResponse.<DepartmentScheduleService.View>builder()
                .result(notified(roundId, () -> service.save(roundId, departmentId, request)))
                .build();
    }

    @PostMapping("/{departmentId}/advance")
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA')")
    @Operation(summary = "Chuyển khoa sang Chấm điểm ngay hôm nay")
    public ApiResponse<DepartmentScheduleService.View> advance(
            @PathVariable String roundId, @PathVariable String departmentId) {
        return ApiResponse.<DepartmentScheduleService.View>builder()
                .result(notified(roundId, () -> service.advance(roundId, departmentId)))
                .build();
    }

    @PostMapping("/{departmentId}/extend")
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA')")
    @Operation(
            summary = "Gia hạn Nộp / Chấm của khoa",
            description =
                    "Chỉ lùi ngày kết thúc; nộp trễ trong lúc chấm thì bài tự vào hội đồng khoa đang mở.")
    public ApiResponse<DepartmentScheduleService.View> extend(
            @PathVariable String roundId,
            @PathVariable String departmentId,
            @RequestBody DepartmentScheduleService.ExtendRequest request) {
        return ApiResponse.<DepartmentScheduleService.View>builder()
                .result(notified(roundId, () -> service.extend(roundId, departmentId, request)))
                .build();
    }

    @PostMapping("/{departmentId}/finish-scoring")
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA')")
    @Operation(
            summary = "Kết thúc Chấm của khoa",
            description = "Chốt kết quả theo phiếu đã có; bài đạt chuyển lên cấp Trường.")
    public ApiResponse<DepartmentScheduleService.FinishResult> finish(
            @PathVariable String roundId, @PathVariable String departmentId) {
        return ApiResponse.<DepartmentScheduleService.FinishResult>builder()
                .result(notified(roundId, () -> service.finishScoring(roundId, departmentId)))
                .build();
    }

    @DeleteMapping("/{departmentId}")
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA')")
    @Operation(summary = "Bỏ lịch riêng của khoa (theo lịch đợt)")
    public ApiResponse<DepartmentScheduleService.View> reset(
            @PathVariable String roundId, @PathVariable String departmentId) {
        return ApiResponse.<DepartmentScheduleService.View>builder()
                .result(notified(roundId, () -> service.reset(roundId, departmentId)))
                .build();
    }
}
