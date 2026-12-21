package fit.iuh.innovation.dto.response.form;

import java.util.Date;
import java.util.List;

/**
 * Một file tạo cho sáng kiến từ một biểu mẫu của đợt (Mẫu 1, Mẫu 2…), kèm các file tác giả đã đính
 * kèm trong biểu mẫu đó.
 */
public record InnovationDocumentResponse(
        String id,
        String fileName,
        String templateId,
        String templateType,
        Date createdAt,
        List<AttachedFile> attachments) {
    /** Một file tác giả đính kèm; mở qua /api/form-templates/attachments/{fileToken}. */
    public record AttachedFile(String fileName, String fileToken) {}
}
