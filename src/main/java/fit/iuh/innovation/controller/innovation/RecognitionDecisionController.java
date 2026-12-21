package fit.iuh.innovation.controller.innovation;

import fit.iuh.innovation.service.innovation.RecognitionDecisionService;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.dto.response.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * REST API {@code /api/recognition-decisions}: Phòng QLKH ban hành quyết định công nhận sáng kiến.
 */
@RestController
@RequestMapping("/api/recognition-decisions")
@RequiredArgsConstructor
public class RecognitionDecisionController {
    private final RecognitionDecisionService service;

    @GetMapping("/pending")
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT')")
    @Operation(summary = "Sáng kiến Trường đã duyệt, chờ quyết định công bố")
    public ApiResponse<PageResponse<RecognitionDecisionService.Pending>> pending(
            @RequestParam(required = false) String roundId,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.<PageResponse<RecognitionDecisionService.Pending>>builder()
                .result(PageResponse.slice(service.pending(roundId, q), page, size))
                .build();
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT')")
    @Operation(summary = "Các quyết định công bố đã ban hành")
    public ApiResponse<PageResponse<RecognitionDecisionService.View>> list(
            @RequestParam(required = false) String roundId,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.<PageResponse<RecognitionDecisionService.View>>builder()
                .result(PageResponse.slice(service.list(roundId, q), page, size))
                .build();
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT')")
    @Operation(
            summary = "Công bố sáng kiến",
            description =
                    "Nhập số quyết định, ngày ký, file PDF; các sáng kiến đã chọn chuyển Đã công nhận.")
    public ApiResponse<RecognitionDecisionService.View> publish(
            @RequestParam String roundId,
            @RequestParam String decisionNumber,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate issuedDate,
            @RequestParam("innovationIds") List<String> innovationIds,
            @RequestParam("file") MultipartFile file) {
        return ApiResponse.<RecognitionDecisionService.View>builder()
                .result(service.publish(roundId, decisionNumber, issuedDate, innovationIds, file))
                .build();
    }

    @GetMapping("/{id}/file")
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Resource> file(@PathVariable String id) {
        var file = service.download(id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline()
                                .filename(file.name(), StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(file.resource());
    }
}
