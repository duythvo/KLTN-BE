package fit.iuh.dto.response;

import java.util.List;

public record ScoringCriteriaResponse(
        String id,
        String name,
        Integer maxScore,
        List<SubCriteriaResponse> subCriteria
) {}
