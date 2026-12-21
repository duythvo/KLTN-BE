package fit.iuh.innovation.controller.form;

import fit.iuh.innovation.dto.response.form.DocumentGenerateResponse;
import fit.iuh.innovation.service.form.marker.MarkerDocumentService;
import fit.iuh.shared.dto.response.ApiResponse;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * REST API {@code /api/form-templates}: điền biểu mẫu v3 — xem trước, tạo văn bản, đọc lại giá trị
 * đã lưu.
 */
@RestController
@RequestMapping("/api/form-templates")
@RequiredArgsConstructor
public class MarkerDocumentController {
    private final MarkerDocumentService documents;

    public record GenerateRequest(
            String versionId,
            Map<String, Object> values,
            String missingPolicy,
            fit.iuh.innovation.dto.request.form.SourceContext context) {
        public GenerateRequest(String versionId, Map<String, Object> values, String missingPolicy) {
            this(versionId, values, missingPolicy, null);
        }
    }

    private final fit.iuh.innovation.service.form.marker.TemplateSourceResolver sources;

    @GetMapping("/source-catalog")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<fit.iuh.innovation.service.form.marker.TemplateSourceResolver.Catalog>
            catalog(@RequestParam(required = false) String roundId) {
        return ApiResponse
                .<fit.iuh.innovation.service.form.marker.TemplateSourceResolver.Catalog>builder()
                .result(sources.catalog(roundId))
                .build();
    }

    @GetMapping("/source-innovations")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<
                    java.util.List<
                            fit.iuh.innovation.service.form.marker.TemplateSourceResolver.Option>>
            innovations(
                    @RequestParam String roundId,
                    @RequestParam(required = false) String departmentId) {
        return ApiResponse
                .<java.util.List<
                                fit.iuh.innovation.service.form.marker.TemplateSourceResolver
                                        .Option>>
                        builder()
                .result(sources.innovationOptions(roundId, departmentId))
                .build();
    }

    @PostMapping("/{id}/resolve")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<fit.iuh.innovation.service.form.marker.TemplateSourceResolver.Resolved>
            resolve(@PathVariable String id, @RequestBody GenerateRequest request) {
        return ApiResponse
                .<fit.iuh.innovation.service.form.marker.TemplateSourceResolver.Resolved>builder()
                .result(
                        documents.resolve(
                                id, request.versionId(), request.values(), request.context()))
                .build();
    }

    @GetMapping("/{id}/marker-documents/{documentId}/input")
    @PreAuthorize(
            "isAuthenticated()") // mọi người nộp sáng kiến được; quyền sở hữu kiểm tra ở service
    public ApiResponse<MarkerDocumentService.SavedInput> readInput(
            @PathVariable String id, @PathVariable String documentId) {
        return ApiResponse.<MarkerDocumentService.SavedInput>builder()
                .result(documents.readInput(id, documentId))
                .build();
    }

    @PostMapping("/{id}/marker-generate")
    @PreAuthorize(
            "isAuthenticated()") // mọi người nộp sáng kiến được; quyền sở hữu kiểm tra ở service
    public ApiResponse<DocumentGenerateResponse> generate(
            @PathVariable String id, @RequestBody GenerateRequest request) {
        return ApiResponse.<DocumentGenerateResponse>builder()
                .result(
                        documents.generateForContext(
                                id,
                                request.versionId(),
                                request.values(),
                                request.missingPolicy(),
                                request.context()))
                .build();
    }

    /** Văn bản đã điền để xem trước trên màn hình khi người dùng còn đang nhập; không lưu gì. */
    @PostMapping("/{id}/marker-preview")
    @PreAuthorize(
            "isAuthenticated()") // mọi người nộp sáng kiến được; quyền sở hữu kiểm tra ở service
    public ResponseEntity<byte[]> preview(
            @PathVariable String id, @RequestBody GenerateRequest request) {
        return ResponseEntity.ok()
                .contentType(
                        MediaType.parseMediaType(
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .body(
                        documents.preview(
                                id, request.versionId(), request.values(), request.context()));
    }
}
