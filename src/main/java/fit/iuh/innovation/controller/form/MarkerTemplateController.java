package fit.iuh.innovation.controller.form;

import fit.iuh.innovation.dto.request.form.MarkerTemplateUploadRequest;
import fit.iuh.innovation.dto.response.form.MarkerTemplateUploadResponse;
import fit.iuh.innovation.dto.response.form.TemplateVersionInfo;
import fit.iuh.innovation.service.form.marker.MarkerTemplateService;
import fit.iuh.shared.dto.response.ApiResponse;
import java.nio.charset.StandardCharsets;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/**
 * REST API {@code /api/form-templates}: lưu phiên bản biểu mẫu v3 (file gốc, file đã biên dịch,
 * schema) và tải file.
 */
@RestController
@RequestMapping("/api/form-templates")
@RequiredArgsConstructor
public class MarkerTemplateController {
    private final MarkerTemplateService service;

    @PostMapping(value = "/marker", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    public ApiResponse<MarkerTemplateUploadResponse> create(
            @RequestPart("metadata") MarkerTemplateUploadRequest metadata,
            @RequestPart("original") MultipartFile original,
            @RequestPart("compiled") MultipartFile compiled) {
        return ApiResponse.<MarkerTemplateUploadResponse>builder()
                .result(service.create(metadata, original, compiled))
                .build();
    }

    @PostMapping(value = "/{id}/marker-versions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    public ApiResponse<MarkerTemplateUploadResponse> addVersion(
            @PathVariable String id,
            @RequestPart("metadata") MarkerTemplateUploadRequest metadata,
            // v3:
            // có thể bỏ trống khi metadata.originalSha256 trùng file gốc của phiên bản trước
            @RequestPart(value = "original", required = false) MultipartFile original,
            @RequestPart("compiled") MultipartFile compiled) {
        return ApiResponse.<MarkerTemplateUploadResponse>builder()
                .result(service.addVersion(id, metadata, original, compiled))
                .build();
    }

    @GetMapping("/{id}/marker-versions")
    public ApiResponse<List<TemplateVersionInfo>> versions(@PathVariable String id) {
        return ApiResponse.<List<TemplateVersionInfo>>builder()
                .result(service.listVersions(id))
                .build();
    }

    @GetMapping("/{id}/marker-versions/{versionId}/{kind}")
    public ResponseEntity<Resource> download(
            @PathVariable String id,
            @PathVariable String versionId,
            @PathVariable String kind,
            @RequestHeader(value = HttpHeaders.IF_NONE_MATCH, required = false)
                    String ifNoneMatch) {
        // phiên bản không bao giờ đổi:
        // trình duyệt giữ file và chỉ hỏi lại kèm ETag (→ 304, không tải lại)
        String etag = service.etag(id, versionId, kind);
        CacheControl cache =
                CacheControl.maxAge(java.time.Duration.ofDays(365)).cachePrivate().immutable();
        if (etag != null && etag.equals(ifNoneMatch))
            return ResponseEntity.status(HttpStatus.NOT_MODIFIED)
                    .eTag(etag)
                    .cacheControl(cache)
                    .build();
        var resource = service.download(id, versionId, kind);
        return ResponseEntity.ok()
                .eTag(etag)
                .cacheControl(cache)
                .contentType(
                        MediaType.parseMediaType(
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(kind + ".docx", StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .body(resource);
    }
}
