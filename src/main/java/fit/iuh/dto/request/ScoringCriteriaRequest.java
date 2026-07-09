package fit.iuh.dto.request;

import java.util.List;

public record ScoringCriteriaRequest(
        String name,
        Integer maxScore,
        List<SubCriteriaReqquest> subCriteriaRequests
) {
}
