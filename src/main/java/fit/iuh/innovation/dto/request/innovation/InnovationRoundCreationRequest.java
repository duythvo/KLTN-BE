package fit.iuh.innovation.dto.request.innovation;

import fit.iuh.innovation.entity.enums.InnovationRoundStatus;

import java.util.Date;
import java.util.List;

public record InnovationRoundCreationRequest(
        String name,
        Date startDate,
        Date endDate,
        String description,
        String academicYear,
        InnovationRoundStatus innovationRoundStatus,
        InnovationDecisionRequest innovationDecisionRequest,
        List<InnovationPhaseRequest> innovationPhaseRequests
){}
