package fit.iuh.controller.form;

import fit.iuh.dto.request.form.FormFieldConfigRequest;
import fit.iuh.dto.response.ApiResponse;
import fit.iuh.dto.response.form.*;
import fit.iuh.service.form.FormTemplateService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

import fit.iuh.repository.form.FormTemplateRepository;
import fit.iuh.service.storage.FileStorageService;
import fit.iuh.entity.FormTemplate;
import fit.iuh.entity.TemplateVersion;
import fit.iuh.exception.AppException;
import fit.iuh.exception.ErrorCode;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/**
 * REST controller for document template management.
 * <p>
 * Only users with QUAN_TRI_VIEN_HE_THONG or QUAN_TRI_VIEN_QLKH_HTQT roles can manage templates.
 * All endpoints require JWT authentication.
 */
@RestController
@RequestMapping("/api/form-templates")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@SecurityRequirement(name = "bearer-key")
@Tag(name = "Form Template", description = "APIs for managing document templates")
public class FormTemplateController {

    FormTemplateService formTemplateService;
    FileStorageService fileStorageService;
    FormTemplateRepository formTemplateRepository;

    /**
     * Upload a .docx template file and scan it for placeholders.
     * The response includes the list of detected placeholders.
     */
    @PostMapping(value = "/upload", consumes = "multipart/form-data")
    @PreAuthorize("hasAnyRole('QUAN_TRI_VIEN_HE_THONG', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    @Operation(summary = "Upload a .docx template and scan for placeholders")
    ApiResponse<FormTemplateUploadResponse> uploadTemplate(
            @RequestParam(value = "innovationRoundId", required = false) String innovationRoundId,
            @RequestParam("name") String name,
            @RequestParam(value = "templateType", required = false) String templateType,
            @RequestParam(value = "targetAudience", required = false) String targetAudience,
            @RequestParam("file") MultipartFile file) {
        return ApiResponse.<FormTemplateUploadResponse>builder()
                .result(formTemplateService.uploadTemplate(innovationRoundId, name, templateType, targetAudience, file))
                .build();
    }

    @PutMapping("/{templateId}/toggle-library")
    @PreAuthorize("hasAnyRole('QUAN_TRI_VIEN_HE_THONG', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    @Operation(summary = "Toggle whether a template belongs to the system Template Library")
    ApiResponse<FormTemplateDetailResponse> toggleLibrary(
            @PathVariable String templateId,
            @RequestParam(value = "isLibrary", defaultValue = "true") boolean isLibrary) {
        return ApiResponse.<FormTemplateDetailResponse>builder()
                .result(formTemplateService.toggleLibraryTemplate(templateId, isLibrary))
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
    @PreAuthorize("hasAnyRole('QUAN_TRI_VIEN_HE_THONG', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    @Operation(summary = "Clone a template (including file and fields) to a target draft round or as a library copy")
    ApiResponse<FormTemplateDetailResponse> cloneTemplateToRound(
            @PathVariable String templateId,
            @PathVariable(required = false) String targetRoundId) {
        return ApiResponse.<FormTemplateDetailResponse>builder()
                .result(formTemplateService.cloneTemplateToRound(templateId, targetRoundId))
                .build();
    }

    /**
     * Configure field metadata for a template's placeholders.
     * Each field has a key, label, and type (required), plus optional metadata.
     */
    @PutMapping("/{templateId}/fields")
    @PreAuthorize("hasAnyRole('QUAN_TRI_VIEN_HE_THONG', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    @Operation(summary = "Configure field metadata for a template")
    ApiResponse<FormTemplateDetailResponse> configureFields(
            @PathVariable String templateId,
            @RequestBody @Valid List<FormFieldConfigRequest> fields) {
        return ApiResponse.<FormTemplateDetailResponse>builder()
                .result(formTemplateService.configureFields(templateId, fields))
                .build();
    }

    /**
     * Activate a template, making it available for users.
     */
    @PostMapping("/{templateId}/activate")
    @PreAuthorize("hasAnyRole('QUAN_TRI_VIEN_HE_THONG', 'QUAN_TRI_VIEN_QLKH_HTQT')")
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
     * Re-scan a template's .docx file for placeholders.
     */
    @GetMapping("/{templateId}/placeholders")
    @PreAuthorize("hasAnyRole('QUAN_TRI_VIEN_HE_THONG', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    @Operation(summary = "Re-scan template for placeholders")
    public ApiResponse<List<PlaceholderInfoResponse>> rescanPlaceholders(@PathVariable String templateId) {
        return ApiResponse.<List<PlaceholderInfoResponse>>builder()
                .result(formTemplateService.rescanPlaceholders(templateId))
                .build();
    }

    @Deprecated
    @PostMapping("/{id}/apply-visual-editor")
    @PreAuthorize("hasAnyRole('QUAN_TRI_VIEN_HE_THONG', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    @Operation(summary = "[DEPRECATED] Apply visual editor changes — use POST /{id}/fields/run instead")
    public ApiResponse<List<PlaceholderInfoResponse>> applyVisualEditor(
            @PathVariable String id,
            @RequestBody @Valid List<fit.iuh.dto.request.form.VisualReplacementRequest> requests) {
        List<PlaceholderInfoResponse> placeholders = formTemplateService.applyVisualEditor(id, requests);
        return ApiResponse.<List<PlaceholderInfoResponse>>builder()
                .code(1000)
                .result(placeholders)
                .build();
    }

    /**
     * Delete a template and its associated files.
     */
    @DeleteMapping("/{templateId}")
    @PreAuthorize("hasAnyRole('QUAN_TRI_VIEN_HE_THONG', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    @Operation(summary = "Delete a template")
    ApiResponse<Void> deleteTemplate(@PathVariable String templateId) {
        formTemplateService.deleteTemplate(templateId);
        return ApiResponse.<Void>builder().message("Template đã được xóa").build();
    }

    /**
     * Download the .docx template file.
     */
    @GetMapping("/{id}/download")
    @Operation(summary = "Download .docx template document")
    public ResponseEntity<Resource> downloadTemplate(@PathVariable String id) {
        FormTemplate template = formTemplateRepository.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_NOT_FOUND));

        String fileKey = template.getTemplateFilePath();
        if (template.getVersions() != null && !template.getVersions().isEmpty()) {
            TemplateVersion latest = template.getVersions().stream()
                    .max(java.util.Comparator.comparingInt(TemplateVersion::getVersionNumber))
                    .orElse(null);
            if (latest != null && latest.getFileKey() != null && !latest.getFileKey().isBlank()) {
                fileKey = latest.getFileKey();
            }
        }

        Resource resource = fileStorageService.loadAsResource(fileKey);
        long contentLength = -1;
        try {
            contentLength = resource.contentLength();
        } catch (Exception ignored) {}

        var builder = ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + template.getOriginalFileName() + "\"");

        if (contentLength > 0) {
            builder.contentLength(contentLength);
        }
        return builder.body(resource);
    }
}
