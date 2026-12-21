package fit.iuh.innovation.controller.innovation;

import fit.iuh.innovation.service.innovation.DecisionFileService;
import fit.iuh.shared.dto.response.ApiResponse;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** File PDF quyết định — dùng chung cho mục thư viện và quyết định đã sao chép vào đợt. */
@RestController
@RequestMapping("/api/innovation-decisions/{id}/file")
@RequiredArgsConstructor
public class DecisionFileController {
    private final DecisionFileService service;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT')")
    public ApiResponse<String> upload(
            @PathVariable String id, @RequestParam("file") MultipartFile file) {
        return ApiResponse.<String>builder().result(service.upload(id, file)).build();
    }

    @DeleteMapping
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_QLKH_HTQT')")
    public ApiResponse<Void> remove(@PathVariable String id) {
        service.remove(id);
        return ApiResponse.<Void>builder().message("Đã gỡ file quyết định").build();
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<Resource> download(@PathVariable String id) {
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
