package fit.iuh.dto.response;

import java.util.List;

public record InnovationRoundCreationResponse (
        InnovationRoundResponse innovationRound,
        InnovationDecisionResponse innovationDecisionResponse,
        List<InnovationPhaseResponse> innovationPhases
){}
