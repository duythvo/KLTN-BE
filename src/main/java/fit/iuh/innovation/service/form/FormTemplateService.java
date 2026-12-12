package fit.iuh.innovation.service.form;

import fit.iuh.innovation.dto.response.form.*;

import java.util.List;

/**
 * Service interface for managing document templates.
 * Template lifecycle (activate, list, library, clone, delete); v3 templates are saved by MarkerTemplateService.
 */
public interface FormTemplateService {

    /**
     * Activate a template, making it available for users to fill.
     *
     * @param templateId the template to activate
     */
    void activateTemplate(String templateId);

    /**
     * Kích hoạt mọi mẫu nháp đã cấu hình (v3, có biến) của đợt. {@code requireForms}: đợt phải có Mẫu 1 và Mẫu 2
     * đang hoạt động, nếu không thì báo lỗi (lấy từ thư viện hoặc thêm mẫu mới cho đợt).
     */
    void activateRoundTemplates(String roundId, boolean requireForms);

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
     * Delete a template and its associated files.
     *
     * @param templateId the template to delete
     */
    void deleteTemplate(String templateId);

    void removeTemplateFromRound(String templateId, String roundId);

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

    /**
     * Mẫu 4 / Mẫu 5 (danh sách công bố) của đợt: dùng bản của đợt nếu có, không thì sao chép bản mới nhất trong thư viện vào đợt.
     * Trả id mẫu để QLKH mở trang điền (danh sách sáng kiến được Trường công nhận lấy tự động theo đợt).
     */
    String announcementTemplate(String roundId, String templateType);

}
