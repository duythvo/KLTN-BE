package fit.iuh.innovation.service.form;

import fit.iuh.innovation.dto.response.form.*;
import java.util.List;

/**
 * Quản lý vòng đời biểu mẫu: kích hoạt, liệt kê, thư viện, sao chép, xóa. Biểu mẫu v3 được lưu bởi
 * MarkerTemplateService.
 */
public interface FormTemplateService {

    /**
     * Kích hoạt biểu mẫu để người dùng điền được.
     *
     * @param templateId biểu mẫu cần kích hoạt
     */
    void activateTemplate(String templateId);

    /**
     * Kích hoạt mọi mẫu nháp đã cấu hình (v3, có biến) của đợt. {@code requireForms}: đợt phải có
     * Mẫu 1 và Mẫu 2 đang hoạt động, nếu không thì báo lỗi (lấy từ thư viện hoặc thêm mẫu mới cho
     * đợt).
     */
    void activateRoundTemplates(String roundId, boolean requireForms);

    /**
     * Chi tiết biểu mẫu kèm toàn bộ trường đã cấu hình.
     *
     * @param templateId id biểu mẫu
     * @return chi tiết biểu mẫu
     */
    FormTemplateDetailResponse getTemplateDetail(String templateId);

    /**
     * Các biểu mẫu của một đợt sáng kiến.
     *
     * @param innovationRoundId id đợt
     * @return danh sách tóm tắt biểu mẫu
     */
    List<FormTemplateListResponse> getTemplatesByRound(String innovationRoundId);

    /**
     * Xóa biểu mẫu và các file đi kèm.
     *
     * @param templateId biểu mẫu cần xóa
     */
    void deleteTemplate(String templateId);

    void removeTemplateFromRound(String templateId, String roundId);

    /** Đánh dấu / bỏ đánh dấu biểu mẫu thuộc Thư viện biểu mẫu của hệ thống. */
    FormTemplateDetailResponse toggleLibraryTemplate(String templateId, boolean isLibrary);

    /** Các biểu mẫu trong Thư viện biểu mẫu của hệ thống. */
    List<FormTemplateListResponse> getLibraryTemplates();

    /** Mọi biểu mẫu (thư viện và tất cả các đợt), mới nhất trước, kèm phiên bản engine. */
    List<FormTemplateListResponse> getAllTemplates();

    /** Sao chép một biểu mẫu (trường và file docx) sang đợt đích. */
    FormTemplateDetailResponse cloneTemplateToRound(String templateId, String targetRoundId);

    /**
     * Mẫu 4 / Mẫu 5 (danh sách công bố) của đợt: dùng bản của đợt nếu có, không thì sao chép bản
     * mới nhất trong thư viện vào đợt. Trả id mẫu để QLKH mở trang điền (danh sách sáng kiến được
     * Trường công nhận lấy tự động theo đợt).
     */
    String announcementTemplate(String roundId, String templateType);
}
