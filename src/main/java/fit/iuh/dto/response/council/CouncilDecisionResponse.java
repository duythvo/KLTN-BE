package fit.iuh.dto.response.council;

import fit.iuh.entity.enums.InnovationStatus;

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
