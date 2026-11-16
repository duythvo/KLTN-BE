package fit.iuh.innovation.dto.request.innovation;

import java.util.Date;
import java.util.List;

public record InnovationDecisionRequest(
        String decisionNumber,
        Integer yearDecision,
        Date issuedDate,
        String title,
        String contentGuide,
        List<ScoringCriteriaRequest> scoringCriteriaRequests,
        Integer passingScore,
        String sourceDecisionId
){
    public InnovationDecisionRequest(String number,Integer year,Date date,String title,String guide,List<ScoringCriteriaRequest> criteria) {
        this(number,year,date,title,guide,criteria,80,null);
    }
}
//
