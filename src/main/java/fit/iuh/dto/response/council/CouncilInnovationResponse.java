package fit.iuh.dto.response.council;

import fit.iuh.entity.enums.InnovationStatus;

import java.util.Date;

public record CouncilInnovationResponse(
        String id,
        String innovationId,
        String innovationName,
        InnovationStatus status,
        String authorName,
        String departmentName,
        Date assignedAt,
        String assignedBy,
        Double averageScore,
        Long scoreCount
) {
}