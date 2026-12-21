package fit.iuh.innovation.dto.request.form;

import java.util.List;

/**
 * @param originalSha256 SHA-256 (hex) of the original upload. When a new v3 version is saved
 *     without the "original" part, the server reuses the previous version's original if the hashes
 *     match.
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
