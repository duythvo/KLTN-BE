package fit.iuh.innovation.dto.response;

import java.util.List;

public record ScoringCriteriaResponse(
        String id,
        String name,
        Integer maxScore,
        List<SubCriteriaResponse> subCriteria,
        String scoringMode,
        Integer sortOrder) {
    public ScoringCriteriaResponse(
            String id, String name, Integer max, List<SubCriteriaResponse> children) {
        this(id, name, max, children, "SUM", 0);
    }
}
