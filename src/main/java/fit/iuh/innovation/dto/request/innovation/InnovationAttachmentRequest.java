package fit.iuh.innovation.dto.request.innovation;


public record InnovationAttachmentRequest (
    String fileName,
    String pathUrl,
    String type,
    Long fileSize
){}
