package fit.iuh.innovation.dto.request.innovation;

import java.util.List;

public record ScoringCriteriaRequest(
        String name,
        Integer maxScore,
        List<SubCriteriaReqquest> subCriteriaRequests,
        String scoringMode) {
    public ScoringCriteriaRequest(
            String name, Integer maxScore, List<SubCriteriaReqquest> children) {
        this(name, maxScore, children, "SUM");
    }
}
