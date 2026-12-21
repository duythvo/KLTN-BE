package fit.iuh.innovation.dto.response;

import java.util.List;

/** Chi tiết đợt sáng kiến (kèm giai đoạn và bộ quy tắc chấm). */
public record InnovationRoundCreationResponse(
        InnovationRoundResponse innovationRound,
        InnovationDecisionResponse innovationDecisionResponse,
        List<InnovationPhaseResponse> innovationPhases) {}
