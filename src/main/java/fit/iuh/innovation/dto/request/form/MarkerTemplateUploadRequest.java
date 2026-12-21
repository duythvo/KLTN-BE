package fit.iuh.innovation.dto.request.form;

import java.util.List;

/**
 * @param originalSha256 SHA-256 (hex) của file gốc tải lên. Khi lưu phiên bản v3 mới mà không gửi
 *     phần "original", server dùng lại file gốc của phiên bản trước nếu mã băm khớp.
 */
public record MarkerTemplateUploadRequest(
        String name,
        String description,
        String innovationRoundId,
        String templateType,
        String targetAudience,
        String engineVersion,
        Integer schemaVersion,
        List<MarkerFieldSchema> fields,
        String originalSha256) {
    public MarkerTemplateUploadRequest(
            String name,
            String description,
            String innovationRoundId,
            String templateType,
            String targetAudience,
            String engineVersion,
            Integer schemaVersion,
            List<MarkerFieldSchema> fields) {
        this(
                name,
                description,
                innovationRoundId,
                templateType,
                targetAudience,
                engineVersion,
                schemaVersion,
                fields,
                null);
    }
}
