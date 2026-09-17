package fit.iuh.dto.response.council;

import fit.iuh.entity.enums.InnovationStatus;

public record CouncilInnovationResponse(
        String innovationId,
        String innovationName,
        InnovationStatus status,
        boolean isScore,
        Double averageScore,
        Long scoreCount
) {
}