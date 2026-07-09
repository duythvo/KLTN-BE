package fit.iuh.dto.response;

import fit.iuh.entity.InnovationPhase;
import fit.iuh.entity.ScoringCriteria;

import java.util.Date;
import java.util.List;

public record InnovationDecisionResponse (
        String innovation_decision_id,
        String decisionNumber,
        String title,
        Date issuedDate,
        List<ScoringCriteria> scoringCriteria
) {

}
