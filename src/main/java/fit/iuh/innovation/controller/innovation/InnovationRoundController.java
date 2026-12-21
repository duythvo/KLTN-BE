package fit.iuh.innovation.controller.innovation;

import fit.iuh.innovation.dto.request.innovation.InnovationRoundCreationRequest;
import fit.iuh.innovation.dto.response.InnovationRoundCreationResponse;
import fit.iuh.innovation.dto.response.InnovationRoundResponse;
import fit.iuh.innovation.service.innovation.InnovationRoundService;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.dto.response.PageResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.*;

/**
 * REST API {@code /api/innovation-rounds}: tạo, sửa, gia hạn, kích hoạt, chuyển giai đoạn và xóa
 * đợt sáng kiến.
 */
@RestController
@RequestMapping("/api/innovation-rounds")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
public class InnovationRoundController {

    InnovationRoundService innovationRoundService;
    fit.iuh.innovation.service.innovation.support.PhaseChangeNotifier phaseNotifier;

    /** Sửa đợt rồi báo người liên quan nếu thời gian giai đoạn thật sự đổi. */
    private <T> T notified(String roundId, java.util.function.Supplier<T> action) {
        var before = phaseNotifier.snapshot(roundId);
        T result = action.get();
        phaseNotifier.notifyIfChanged(before);
        return result;
    }

    @GetMapping("/{id}/operation-window")
    public ApiResponse<fit.iuh.innovation.dto.response.InnovationOperationWindowResponse>
            getOperationWindow(@PathVariable String id) {
        return ApiResponse
                .<fit.iuh.innovation.dto.response.InnovationOperationWindowResponse>builder()
                .result(innovationRoundService.getOperationWindow(id))
                .build();
    }

    @GetMapping
    ApiResponse<PageResponse<InnovationRoundResponse>> getAll(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String year,
            @RequestParam(required = false) Boolean active,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        Pageable pageable = PageRequest.of(page, size);
        return ApiResponse.<PageResponse<InnovationRoundResponse>>builder()
                .result(innovationRoundService.getAll(keyword, status, year, active, pageable))
                .build();
    }

    @PostMapping
    @org.springframework.security.access.prepost.PreAuthorize(
            "hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    public ApiResponse<InnovationRoundCreationResponse> createInnovationRound(
            @RequestBody InnovationRoundCreationRequest request) {
        return ApiResponse.<InnovationRoundCreationResponse>builder()
                .result(innovationRoundService.createInnovationRound(request))
                .build();
    }

    @GetMapping("/{id}")
    ApiResponse<InnovationRoundCreationResponse> getInnovationRoundById(@PathVariable String id) {
        return ApiResponse.<InnovationRoundCreationResponse>builder()
                .result(innovationRoundService.getInnovationRoundDetail(id))
                .build();
    }

    @PutMapping("/{id}")
    @org.springframework.security.access.prepost.PreAuthorize(
            "hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    ApiResponse<InnovationRoundCreationResponse> updateInnovationRound(
            @PathVariable String id, @RequestBody InnovationRoundCreationRequest request) {
        return ApiResponse.<InnovationRoundCreationResponse>builder()
                .result(
                        notified(
                                id,
                                () -> innovationRoundService.updateInnovationRound(id, request)))
                .build();
    }

    @PatchMapping("/{id}/activate")
    @org.springframework.security.access.prepost.PreAuthorize(
            "hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    public ApiResponse<InnovationRoundCreationResponse> activateInnovationRound(
            @PathVariable String id) {
        return ApiResponse.<InnovationRoundCreationResponse>builder()
                .result(innovationRoundService.activateInnovationRound(id))
                .build();
    }

    @PostMapping("/{id}/announcement-templates/{type}")
    @org.springframework.security.access.prepost.PreAuthorize(
            "hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    @io.swagger.v3.oas.annotations.Operation(
            summary = "Mẫu danh sách công bố của đợt",
            description =
                    "MAU_4 / MAU_5: lấy bản của đợt, chưa có thì sao chép từ thư viện. Trả id mẫu để mở trang điền.")
    public ApiResponse<String> announcementTemplate(
            @PathVariable String id, @PathVariable String type) {
        return ApiResponse.<String>builder()
                .result(innovationRoundService.announcementTemplate(id, type.toUpperCase()))
                .build();
    }

    @PostMapping("/{id}/advance-phase")
    @org.springframework.security.access.prepost.PreAuthorize(
            "hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    @io.swagger.v3.oas.annotations.Operation(
            summary = "Chuyển giai đoạn",
            description =
                    "Kết thúc giai đoạn hiện tại hôm qua, bắt đầu giai đoạn kế tiếp hôm nay; chốt hội đồng của giai đoạn chấm vừa đóng.")
    public ApiResponse<InnovationRoundCreationResponse> advancePhase(@PathVariable String id) {
        return ApiResponse.<InnovationRoundCreationResponse>builder()
                .result(notified(id, () -> innovationRoundService.advancePhase(id)))
                .build();
    }

    @DeleteMapping("/{id}")
    @org.springframework.security.access.prepost.PreAuthorize(
            "hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    ApiResponse<Void> deleteInnovationRound(@PathVariable String id) {
        innovationRoundService.deleteInnovationRound(id);
        return ApiResponse.<Void>builder().message("Đã xóa đợt sáng kiến thành công").build();
    }
}
