package fit.iuh.innovation.controller.form;

import fit.iuh.innovation.dto.request.form.FormFieldConfigRequest;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.innovation.dto.response.form.*;
import fit.iuh.innovation.service.form.FormTemplateService;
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

import fit.iuh.innovation.repository.form.FormTemplateRepository;
import fit.iuh.shared.service.storage.FileStorageService;
import fit.iuh.innovation.entity.FormTemplate;
import fit.iuh.innovation.entity.TemplateVersion;
import fit.iuh.innovation.entity.TemplateField;
import fit.iuh.innovation.entity.enums.TemplateFieldDataType;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.innovation.repository.form.TemplateFieldRepository;
import fit.iuh.innovation.util.DocxGenerator;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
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
@Slf4j
public class FormTemplateController {

    FormTemplateService formTemplateService;
    FileStorageService fileStorageService;
    FormTemplateRepository formTemplateRepository;
    TemplateFieldRepository templateFieldRepository;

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

    /**
     * Upload an image or digital signature to MinIO object storage.
     * Returns the MinIO fileKey (e.g. signatures/uuid.png) and a presigned URL for preview.
     */
    @PostMapping(value = {"/upload-image", "/{id}/upload-image"}, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload image or digital signature to object storage (MinIO)")
    public ApiResponse<java.util.Map<String, String>> uploadImage(
            @RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new AppException(ErrorCode.TEMPLATE_INVALID_FILE);
        }
        String originalFilename = file.getOriginalFilename();
        String ext = "png";
        if (originalFilename != null && originalFilename.contains(".")) {
            ext = originalFilename.substring(originalFilename.lastIndexOf(".") + 1).toLowerCase();
        }
        String uniqueName = java.util.UUID.randomUUID().toString() + "." + ext;
        String subDir = "signatures";
        String fileKey = fileStorageService.store(file, subDir, uniqueName);
        String presignedUrl = fileStorageService.getPresignedUrl(fileKey, 60 * 24 * 7); // 7 days

        return ApiResponse.<java.util.Map<String, String>>builder()
                .message("Tải ảnh lên thành công")
                .result(java.util.Map.of(
                        "fileKey", fileKey,
                        "url", presignedUrl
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
            @RequestBody @Valid List<fit.iuh.innovation.dto.request.form.VisualReplacementRequest> requests) {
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
        TemplateVersion latest = null;
        if (template.getVersions() != null && !template.getVersions().isEmpty()) {
            latest = template.getVersions().stream()
                    .max(java.util.Comparator.comparingInt(TemplateVersion::getVersionNumber))
                    .orElse(null);
            if (latest != null && latest.getFileKey() != null && !latest.getFileKey().isBlank()) {
                fileKey = latest.getFileKey();
            }
        }

        Resource resource = fileStorageService.loadAsResource(fileKey);

        // Ensure latest edited Word HTML and IMAGE variables are synchronized into docx upon download
        if (latest != null) {
            String customHtmlKey = latest.getFileKey() + ".custom.html";
            try {
                Resource customRes = fileStorageService.loadAsResource(customHtmlKey);
                if (customRes != null && customRes.exists()) {
                    try (InputStream cin = customRes.getInputStream();
                         XWPFDocument doc = new XWPFDocument(resource.getInputStream())) {
                        String customHtml = new String(cin.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                        if (customHtml != null && !customHtml.isBlank()) {
                            List<TemplateField> allFields = templateFieldRepository
                                    .findByTemplateVersionIdOrderByParagraphIndexAscRunIndexAscStartOffsetAsc(latest.getId());
                            DocxGenerator.syncHtmlToDocx(doc, customHtml, fileStorageService, allFields);
                            ByteArrayOutputStream baos = new ByteArrayOutputStream();
                            doc.write(baos);
                            byte[] updatedBytes = baos.toByteArray();
                            fileStorageService.store(new ByteArrayInputStream(updatedBytes), "", fileKey);
                            resource = new org.springframework.core.io.ByteArrayResource(updatedBytes);
                            log.info("Synced custom Word HTML into template file {} upon download", fileKey);
                        }
                    }
                }
            } catch (Exception e) {
                log.warn("Could not sync custom HTML on download for template {}: {}", id, e.getMessage());
            }

            List<TemplateField> imageFields = templateFieldRepository
                    .findByTemplateVersionIdOrderByParagraphIndexAscRunIndexAscStartOffsetAsc(latest.getId())
                    .stream()
                    .filter(f -> f.getDataType() == TemplateFieldDataType.IMAGE && f.getTableColumns() != null)
                    .toList();

            if (!imageFields.isEmpty()) {
                try (XWPFDocument doc = new XWPFDocument(resource.getInputStream())) {
                    boolean modified = false;
                    for (TemplateField imgField : imageFields) {
                        try {
                            if (DocxGenerator.replaceFieldTokenEverywhere(doc, imgField, java.util.Collections.emptyMap(), fileStorageService)) {
                                modified = true;
                            }
                        } catch (Exception ignored) {}
                    }
                    if (modified) {
                        ByteArrayOutputStream baos = new ByteArrayOutputStream();
                        doc.write(baos);
                        byte[] updatedBytes = baos.toByteArray();
                        fileStorageService.store(new ByteArrayInputStream(updatedBytes), "", fileKey);
                        resource = new org.springframework.core.io.ByteArrayResource(updatedBytes);
                        log.info("Embedded {} image variables into template file {} upon download", imageFields.size(), fileKey);
                    }
                } catch (Exception e) {
                    log.warn("Could not check/embed image fields in downloadTemplate for {}: {}", id, e.getMessage());
                }
            }
        }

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
