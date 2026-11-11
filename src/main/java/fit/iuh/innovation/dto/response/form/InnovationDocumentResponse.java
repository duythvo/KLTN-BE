package fit.iuh.innovation.dto.response.form;

import java.util.Date;

/** A file generated for an innovation from one of its round's templates (Mẫu 1, Mẫu 2…). */
public record InnovationDocumentResponse(String id, String fileName, String templateId, String templateType, Date createdAt) {}
