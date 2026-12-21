package fit.iuh.innovation.controller.form;

import fit.iuh.innovation.service.form.UnitMinutesService;
import fit.iuh.shared.dto.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/** Mẫu 3 — biên bản họp đơn vị: Quản trị viên khoa (khoa mình) và Phòng QLKH (mọi khoa). */
@RestController
@RequestMapping("/api/unit-minutes")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_KHOA')")
public class UnitMinutesController {
    private final UnitMinutesService service;

    @PostMapping("/template")
    @Operation(
            summary = "Mẫu 3 của đợt",
            description = "Chưa có thì lấy Mẫu 3 mới nhất trong thư viện vào đợt; trả id biểu mẫu.")
    public ApiResponse<String> template(@RequestParam String roundId) {
        return ApiResponse.<String>builder().result(service.template(roundId)).build();
    }

    @GetMapping
    @Operation(
            summary = "Biên bản họp đơn vị đã lập",
            description = "Khoa thấy biên bản của khoa mình; QLKH thấy tất cả.")
    public ApiResponse<fit.iuh.shared.dto.response.PageResponse<UnitMinutesService.View>> list(
            @RequestParam(required = false) String roundId,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        String term = q == null ? "" : q.trim().toLowerCase(java.util.Locale.ROOT);
        var rows =
                service.list(roundId).stream()
                        .filter(
                                v ->
                                        term.isEmpty()
                                                || (v.fileName() != null
                                                        && v.fileName()
                                                                .toLowerCase(java.util.Locale.ROOT)
                                                                .contains(term))
                                                || (v.departmentName() != null
                                                        && v.departmentName()
                                                                .toLowerCase(java.util.Locale.ROOT)
                                                                .contains(term)))
                        .toList();
        return ApiResponse
                .<fit.iuh.shared.dto.response.PageResponse<UnitMinutesService.View>>builder()
                .result(fit.iuh.shared.dto.response.PageResponse.slice(rows, page, size))
                .build();
    }
}
