package fit.iuh.dto.request;

import fit.iuh.entity.Attachment;

import java.util.Date;
import java.util.List;

public record InnovationDecisionRequest(
        String decisionNumber,
        Integer yearDecision,
        Date issuedDate,
        String title,
        String contentGuide,
        List<ScoringCriteriaRequest> scoringCriteriaRequests
){}
//