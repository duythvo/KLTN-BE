package fit.iuh.innovation.dto.response.form;

import java.util.Date;
import java.util.List;

/**
 * A file generated for an innovation from one of its round's templates (Mẫu 1, Mẫu 2…), with the
 * files the author attached in that form.
 */
public record InnovationDocumentResponse(
        String id,
        String fileName,
        String templateId,
        String templateType,
        Date createdAt,
        List<AttachedFile> attachments) {
    /** A file the author attached; opened through /api/form-templates/attachments/{fileToken}. */
    public record AttachedFile(String fileName, String fileToken) {}
}
