package fit.iuh.innovation.controller.form;

import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.innovation.dto.response.form.*;
import fit.iuh.innovation.service.form.FormTemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;

/**
 * REST controller for document template management.
 * <p>
 * Template administrators (QLKH-HTQT, TC-HC, system admins) reach these endpoints; TemplateModuleAccess limits each to its module.
 * All endpoints require JWT authentication.
 */
@RestController
@RequestMapping("/api/form-templates")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
@Tag(name = "Form Template", description = "APIs for managing document templates")
@Slf4j
public class FormTemplateController {

    FormTemplateService formTemplateService;
    fit.iuh.innovation.service.form.marker.FormAttachmentService attachments;

    @PostMapping(value = {"/upload-file", "/{id}/upload-file"}, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload attachment file to object storage (MinIO)")
    public ApiResponse<java.util.Map<String, String>> uploadAttachmentFile(
            @RequestParam("file") MultipartFile file) {
        return ApiResponse.<java.util.Map<String, String>>builder()
                .message("Tải tệp đính kèm lên thành công")
                .result(attachments.upload(file))
                .build();
    }

    @GetMapping("/attachments/{token:.+}")
    @Operation(summary = "Open an attachment from its signed link (authentication required)")
    public org.springframework.http.ResponseEntity<org.springframework.core.io.Resource> openAttachment(@PathVariable String token) {
        var file = attachments.open(token);
        return org.springframework.http.ResponseEntity.ok()
                .contentType(file.mediaType())
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        org.springframework.http.ContentDisposition.attachment()
                                .filename(file.name(), java.nio.charset.StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(org.springframework.http.CacheControl.noStore())
                .body(file.resource());
    }

    @PutMapping("/{templateId}/toggle-library")
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_HE_THONG', 'QUAN_TRI_VIEN_QLKH_HTQT', 'ADMIN_TCHC')")
    @Operation(summary = "Toggle whether a template belongs to the system Template Library")
    ApiResponse<FormTemplateDetailResponse> toggleLibrary(
            @PathVariable String templateId,
            @RequestParam(value = "isLibrary", defaultValue = "true") boolean isLibrary) {
        return ApiResponse.<FormTemplateDetailResponse>builder()
                .result(formTemplateService.toggleLibraryTemplate(templateId, isLibrary))
                .build();
    }

    @GetMapping("/all")
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_HE_THONG', 'QUAN_TRI_VIEN_QLKH_HTQT', 'ADMIN_TCHC')")
    @Operation(summary = "List every template (library and rounds) with its engine version")
    ApiResponse<List<FormTemplateListResponse>> getAllTemplates() {
        return ApiResponse.<List<FormTemplateListResponse>>builder()
                .result(formTemplateService.getAllTemplates())
                .build();
    }

    @GetMapping("/library")
    @Operation(summary = "List all templates in the system Template Library")
    ApiResponse<List<FormTemplateListResponse>> getLibraryTemplates() {
        return ApiResponse.<List<FormTemplateListResponse>>builder()
                .result(formTemplateService.getLibraryTemplates())
                .build();
    }

    @PostMapping(value = {"/{templateId}/clone-to-round/{targetRoundId}", "/{templateId}/clone"})
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_HE_THONG', 'QUAN_TRI_VIEN_QLKH_HTQT', 'ADMIN_TCHC')")
    @Operation(summary = "Clone a template (including file and fields) to a target draft round or as a library copy")
    ApiResponse<FormTemplateDetailResponse> cloneTemplateToRound(
            @PathVariable String templateId,
            @PathVariable(required = false) String targetRoundId) {
        return ApiResponse.<FormTemplateDetailResponse>builder()
                .result(formTemplateService.cloneTemplateToRound(templateId, targetRoundId))
                .build();
    }

    /**
     * Activate a template, making it available for users.
     */
    @PostMapping("/{templateId}/activate")
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_HE_THONG', 'QUAN_TRI_VIEN_QLKH_HTQT', 'ADMIN_TCHC')")
    @Operation(summary = "Activate a template")
    ApiResponse<Void> activateTemplate(@PathVariable String templateId) {
        formTemplateService.activateTemplate(templateId);
        return ApiResponse.<Void>builder().message("Template đã được kích hoạt").build();
    }

    /**
     * Get full detail of a template including all configured fields.
     */
    @GetMapping("/{templateId}")
    @Operation(summary = "Get template detail with all fields")
    ApiResponse<FormTemplateDetailResponse> getTemplateDetail(@PathVariable String templateId) {
        return ApiResponse.<FormTemplateDetailResponse>builder()
                .result(formTemplateService.getTemplateDetail(templateId))
                .build();
    }

    /**
     * List all templates for a specific innovation round.
     */
    @GetMapping
    @Operation(summary = "List templates for an innovation round")
    ApiResponse<List<FormTemplateListResponse>> getTemplatesByRound(
            @RequestParam("innovationRoundId") String innovationRoundId) {
        return ApiResponse.<List<FormTemplateListResponse>>builder()
                .result(formTemplateService.getTemplatesByRound(innovationRoundId))
                .build();
    }

    /**
     * Delete a template and its associated files.
     */
    @DeleteMapping("/{templateId}/rounds/{roundId}")
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_HE_THONG', 'QUAN_TRI_VIEN_QLKH_HTQT', 'ADMIN_TCHC')")
    @Operation(summary = "Remove a template from a round, keeping its library entry")
    ApiResponse<Void> removeTemplateFromRound(@PathVariable String templateId, @PathVariable String roundId) {
        formTemplateService.removeTemplateFromRound(templateId, roundId);
        return ApiResponse.<Void>builder().message("Đã xóa mẫu khỏi đợt").build();
    }

    @DeleteMapping("/{templateId}")
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_HE_THONG', 'QUAN_TRI_VIEN_QLKH_HTQT', 'ADMIN_TCHC')")
    @Operation(summary = "Delete a template")
    ApiResponse<Void> deleteTemplate(@PathVariable String templateId) {
        formTemplateService.deleteTemplate(templateId);
        return ApiResponse.<Void>builder().message("Template đã được xóa").build();
    }

}
