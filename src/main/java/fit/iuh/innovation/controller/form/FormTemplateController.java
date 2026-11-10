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

import fit.iuh.shared.service.storage.FileStorageService;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;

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
@Slf4j
public class FormTemplateController {

    FormTemplateService formTemplateService;
    FileStorageService fileStorageService;

    @PostMapping(value = {"/upload-file", "/{id}/upload-file"}, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload attachment file to object storage (MinIO)")
    public ApiResponse<java.util.Map<String, String>> uploadAttachmentFile(
            @RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new AppException(ErrorCode.TEMPLATE_INVALID_FILE);
        }
        String originalFilename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "document.pdf";
        String subDir = "attachments/" + java.util.UUID.randomUUID();
        String fileKey = fileStorageService.store(file, subDir, originalFilename);
        String presignedUrl = fileStorageService.getPresignedUrl(fileKey, 60 * 24 * 7); // 7 days

        return ApiResponse.<java.util.Map<String, String>>builder()
                .message("Tải tệp đính kèm lên thành công")
                .result(java.util.Map.of(
                        "fileName", originalFilename,
                        "fileKey", fileKey,
                        "fileUrl", presignedUrl
                ))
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

    @GetMapping("/all")
    @PreAuthorize("hasAnyRole('QUAN_TRI_VIEN_HE_THONG', 'QUAN_TRI_VIEN_QLKH_HTQT')")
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
     * Delete a template and its associated files.
     */
    @DeleteMapping("/{templateId}")
    @PreAuthorize("hasAnyRole('QUAN_TRI_VIEN_HE_THONG', 'QUAN_TRI_VIEN_QLKH_HTQT')")
    @Operation(summary = "Delete a template")
    ApiResponse<Void> deleteTemplate(@PathVariable String templateId) {
        formTemplateService.deleteTemplate(templateId);
        return ApiResponse.<Void>builder().message("Template đã được xóa").build();
    }

}
