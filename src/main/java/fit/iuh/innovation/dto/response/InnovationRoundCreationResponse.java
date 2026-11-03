package fit.iuh.innovation.dto.response;

import java.util.List;

public record InnovationRoundCreationResponse (
        InnovationRoundResponse innovationRound,
        InnovationDecisionResponse innovationDecisionResponse,
        List<InnovationPhaseResponse> innovationPhases
){}
