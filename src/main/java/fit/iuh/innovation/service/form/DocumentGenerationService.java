package fit.iuh.innovation.service.form;

import fit.iuh.innovation.dto.request.form.DocumentGenerateRequest;

/** Tạo văn bản từ biểu mẫu và lưu dữ liệu đã điền. */
public interface DocumentGenerationService {

    /**
     * Lưu dữ liệu biểu mẫu và tạo file .docx đã điền.
     *
     * @param request yêu cầu tạo văn bản, chứa dữ liệu đã điền
     * @return id của bản ghi GeneratedDocument vừa tạo
     */
    String generateDocument(DocumentGenerateRequest request);

    /** Các file của một sáng kiến (tác giả, hoặc khoa / hội đồng / quản trị xem được). */
    java.util.List<fit.iuh.innovation.dto.response.form.InnovationDocumentResponse>
            listForInnovation(String innovationId);

    /**
     * Văn bản đã tạo mà người đang đăng nhập được đọc (tác giả, người tạo, hoặc khoa / hội đồng /
     * quản trị).
     */
    fit.iuh.innovation.entity.GeneratedDocument readable(String documentId);

    fit.iuh.innovation.service.form.marker.MarkerDocumentService.SavedInput readInput(
            String documentId);
}
