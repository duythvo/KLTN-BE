package fit.iuh.innovation.controller.form;

import fit.iuh.innovation.service.form.UnitSignatureService;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.dto.response.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Trưởng đơn vị (QTV khoa) ký xác nhận Mẫu 2 của các sáng kiến Khoa đã duyệt. */
@RestController
@RequestMapping("/api/unit-signatures")
@RequiredArgsConstructor
public class UnitSignatureController {
    private final UnitSignatureService service;

    public record SignRequest(List<String> documentIds, String signature) {}

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA')")
    @Operation(summary = "Mẫu 2 chờ ký (signed=false) hoặc đã ký (signed=true) của đơn vị")
    public ApiResponse<PageResponse<UnitSignatureService.Row>> list(@RequestParam(defaultValue = "false") boolean signed,
                                                            @RequestParam(required = false) String roundId,
                                                            @RequestParam(required = false) String q,
                                                            @RequestParam(defaultValue = "0") int page,
                                                            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.<PageResponse<UnitSignatureService.Row>>builder().result(PageResponse.slice(service.list(signed, roundId, q), page, size)).build();
    }

    @PostMapping("/sign")
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA')")
    @Operation(summary = "Ký nhiều văn bản", description = "signature trống: dùng chữ ký trong hồ sơ; có: ảnh chữ ký vẽ tay (data URL).")
    public ApiResponse<UnitSignatureService.SignResult> sign(@RequestBody SignRequest request) {
        return ApiResponse.<UnitSignatureService.SignResult>builder()
                .result(service.sign(request.documentIds(), request.signature())).build();
    }

    @GetMapping("/innovation/{innovationId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Lịch sử ký văn bản của sáng kiến")
    public ApiResponse<List<UnitSignatureService.HistoryItem>> history(@PathVariable String innovationId) {
        return ApiResponse.<List<UnitSignatureService.HistoryItem>>builder().result(service.history(innovationId)).build();
    }
}
