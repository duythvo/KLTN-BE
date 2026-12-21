package fit.iuh.innovation.dto.request.form;

import java.util.List;

/** Optional source configuration; ordinary fields keep their existing schema. */
public record FieldSource(
        String kind,
        String key,
        String templateId,
        List<String> paths,
        String displayFormat,
        List<String> statuses,
        Boolean isScore,
        String roundId,
        String criterionId,
        /**
         * kind "system": parameters of the catalog entry (e.g. title, stage, scope, output of the
         * award list).
         */
        java.util.Map<String, String> params) {
    public FieldSource(
            String kind,
            String key,
            String templateId,
            List<String> paths,
            String displayFormat,
            List<String> statuses,
            Boolean isScore,
            String roundId,
            String criterionId) {
        this(
                kind,
                key,
                templateId,
                paths,
                displayFormat,
                statuses,
                isScore,
                roundId,
                criterionId,
                null);
    }
}
