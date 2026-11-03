package fit.iuh.innovation.dto.response.council;

import fit.iuh.innovation.entity.enums.InnovationStatus;

import java.util.Date;

public record CouncilDecisionResponse(
        String councilId,
        String innovationId,
        String innovationName,
        String decision,
        InnovationStatus newStatus,
        Date decidedAt
) {
}
