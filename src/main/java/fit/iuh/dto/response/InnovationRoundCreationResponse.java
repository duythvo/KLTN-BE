package fit.iuh.dto.response;

import fit.iuh.entity.InnovationPhase;
import fit.iuh.entity.InnovationRound;

import java.util.List;

public record InnovationRoundCreationResponse (
        InnovationRound innovationRound,
//        Integer submissionCount,
//        Integer reviewedCount,
//        Integer approvedCount,
        InnovationDecisionResponse innovationDecisionResponse,
        List<InnovationPhase> innovationPhases
){}
