package fit.iuh.innovation.dto.response;

import java.util.Date;
import java.util.List;

public record InnovationDecisionResponse (
        String innovation_decision_id,
        String decisionNumber,
        String title,
        Date issuedDate,
        String contentGuide,
        List<ScoringCriteriaResponse> scoringCriteria
) {

}
