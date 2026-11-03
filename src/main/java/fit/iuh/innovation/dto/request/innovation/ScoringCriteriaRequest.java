package fit.iuh.innovation.dto.request.innovation;

import java.util.List;

public record ScoringCriteriaRequest(
        String name,
        Integer maxScore,
        List<SubCriteriaReqquest> subCriteriaRequests
) {
}
