package fit.iuh.innovation.service.form;

import fit.iuh.innovation.dto.request.form.FormFieldConfigRequest;
import fit.iuh.innovation.dto.response.form.*;
import fit.iuh.innovation.entity.TemplateVersion;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * Service interface for managing document templates.
 * Handles upload, placeholder scanning, field configuration, and template lifecycle.
 */
public interface FormTemplateService {

    /**
     * Upload a .docx template file and scan it for placeholders.
     *
     * @param innovationRoundId the round this template belongs to
     * @param name              display name for the template
     * @param file              the .docx file
     * @return upload response with detected placeholders
     */
    FormTemplateUploadResponse uploadTemplate(String innovationRoundId, String name, MultipartFile file);

    /**
     * Configure field metadata for a template's placeholders.
     * Replaces all existing field configurations.
     *
     * @param templateId the template to configure
     * @param fields     list of field configurations
     * @return the full template detail with configured fields
     */
    FormTemplateDetailResponse configureFields(String templateId, List<FormFieldConfigRequest> fields);

    /**
     * Activate a template, making it available for users to fill.
     *
     * @param templateId the template to activate
     */
    void activateTemplate(String templateId);

    /**
     * Get full detail of a template including all configured fields.
     *
     * @param templateId the template ID
     * @return full template detail
     */
    FormTemplateDetailResponse getTemplateDetail(String templateId);

    /**
     * List all templates for a specific innovation round.
     *
     * @param innovationRoundId the round ID
     * @return list of template summaries
     */
    List<FormTemplateListResponse> getTemplatesByRound(String innovationRoundId);

    /**
     * Applies visual editor replacements to the template's .docx file and rescans placeholders.
     */
    List<PlaceholderInfoResponse> applyVisualEditor(String templateId, List<fit.iuh.innovation.dto.request.form.VisualReplacementRequest> requests);

    /**
     * Delete a template and its associated files.
     *
     * @param templateId the template to delete
     */
    void deleteTemplate(String templateId);

    /**
     * Re-scan a template's .docx file for placeholders.
     *
     * @param templateId the template to scan
     * @return list of detected placeholders
     */
    List<PlaceholderInfoResponse> rescanPlaceholders(String templateId);

    FormTemplateUploadResponse uploadTemplate(String innovationRoundId, String name, String templateType, String targetAudience, MultipartFile file);

    /**
     * Mark or unmark a template as part of the system Template Library.
     */
    FormTemplateDetailResponse toggleLibraryTemplate(String templateId, boolean isLibrary);

    /**
     * Get all templates saved in the system Template Library.
     */
    List<FormTemplateListResponse> getLibraryTemplates();

    /** Every template (library and all rounds), newest first, with its engine version. */
    List<FormTemplateListResponse> getAllTemplates();

    /**
     * Clone an existing template (and its fields & docx file) to a target round.
     */
    FormTemplateDetailResponse cloneTemplateToRound(String templateId, String targetRoundId);

    TemplateVersion createNewVersion(String templateId, String fileKey, String createdBy);
}
