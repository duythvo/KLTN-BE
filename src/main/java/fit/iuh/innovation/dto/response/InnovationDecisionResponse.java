package fit.iuh.innovation.dto.response;

import java.util.Date;
import java.util.List;

/** Bộ quy tắc chấm của đợt trả về cho giao diện. */
public record InnovationDecisionResponse(
        String innovation_decision_id,
        String decisionNumber,
        String title,
        Date issuedDate,
        String contentGuide,
        List<ScoringCriteriaResponse> scoringCriteria,
        Integer passingScore,
        String sourceDecisionId,
        String decisionFileName) {
    public InnovationDecisionResponse(
            String id,
            String number,
            String title,
            Date date,
            String guide,
            List<ScoringCriteriaResponse> criteria) {
        this(id, number, title, date, guide, criteria, 80, null, null);
    }
}
