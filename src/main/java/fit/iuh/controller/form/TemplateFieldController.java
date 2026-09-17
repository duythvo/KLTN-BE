package fit.iuh.controller.form;

import fit.iuh.dto.request.form.TemplateFieldSaveRequest;
import fit.iuh.dto.response.ApiResponse;
import fit.iuh.dto.response.form.DocumentGenerateResponse;
import fit.iuh.dto.response.form.TemplateFieldResponse;
import fit.iuh.service.form.TemplateFieldService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/form-templates")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
@Tag(name = "Template Field Engine", description = "Run-level field marking and document generation v2")
public class TemplateFieldController {

    TemplateFieldService templateFieldService;

    @GetMapping(value = "/{id}/preview-runs", produces = MediaType.TEXT_HTML_VALUE)
    @Operation(summary = "Render template as run-annotated HTML for field selection")
    public ResponseEntity<String> previewRuns(@PathVariable String id) {
        return ResponseEntity.ok()
                .contentType(MediaType.TEXT_HTML)
                .body(templateFieldService.renderPreviewHtml(id));
    }

    @PostMapping("/{id}/fields/run")
    @PreAuthorize("hasAnyRole('QUAN_TRI_VIEN_HE_THONG', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    @Operation(summary = "Save a run-level field position")
    public ApiResponse<TemplateFieldResponse> saveField(
            @PathVariable String id,
            @RequestBody @Valid TemplateFieldSaveRequest request) {
        request.setTemplateId(id);
        return ApiResponse.<TemplateFieldResponse>builder()
                .result(templateFieldService.saveField(request))
                .build();
    }

    @GetMapping("/{id}/fields/run")
    @Operation(summary = "List saved run-level fields for a template")
    public ApiResponse<List<TemplateFieldResponse>> getFields(@PathVariable String id) {
        return ApiResponse.<List<TemplateFieldResponse>>builder()
                .result(templateFieldService.getFields(id))
                .build();
    }

    @DeleteMapping("/{id}/fields/run/{fieldId}")
    @PreAuthorize("hasAnyRole('QUAN_TRI_VIEN_HE_THONG', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    @Operation(summary = "Delete a run-level field")
    public ApiResponse<Void> deleteField(@PathVariable String id, @PathVariable String fieldId) {
        templateFieldService.deleteField(fieldId);
        return ApiResponse.<Void>builder().message("Đã xóa trường").build();
    }

    @PostMapping("/{id}/generate-v2")
    @PreAuthorize("hasAnyRole('GIANG_VIEN','QUAN_TRI_VIEN_KHOA','TRUONG_KHOA','QUAN_TRI_VIEN_QLKH_HTQT','QUAN_TRI_VIEN_HE_THONG')")
    @Operation(summary = "Generate document using run-level fields (v2) — returns presigned URLs")
    public ApiResponse<DocumentGenerateResponse> generateV2(
            @PathVariable String id,
            @RequestBody Map<String, Object> data) {
        return ApiResponse.<DocumentGenerateResponse>builder()
                .result(templateFieldService.generateDocumentV2(id, data))
                .build();
    }
}
