package fit.iuh.innovation.dto.request.innovation;

/** Một file đính kèm của hồ sơ sáng kiến. */
public record InnovationAttachmentRequest(
        String fileName, String pathUrl, String type, Long fileSize) {}
