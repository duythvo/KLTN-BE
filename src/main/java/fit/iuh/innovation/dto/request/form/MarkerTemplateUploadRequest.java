package fit.iuh.innovation.dto.request.form;

import java.util.List;

public record MarkerTemplateUploadRequest(
        String name, String description, String innovationRoundId, String templateType,
        String targetAudience, String engineVersion, Integer schemaVersion, List<MarkerFieldSchema> fields) {}
