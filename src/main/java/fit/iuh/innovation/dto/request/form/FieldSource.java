package fit.iuh.innovation.dto.request.form;

import java.util.List;

/** Optional source configuration; ordinary fields keep their existing schema. */
public record FieldSource(String kind, String key, String templateId, List<String> paths,
        String displayFormat, List<String> statuses, Boolean isScore, String roundId, String criterionId) {}
