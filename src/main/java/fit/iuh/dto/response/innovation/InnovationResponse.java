package fit.iuh.dto.response.innovation;

import fit.iuh.entity.enums.InnovationStatus;

import java.util.Date;

public record InnovationResponse(
        String id,
        String innovationName,
        String academicYear,
        String basicText,
        InnovationStatus status,
        Boolean isScore,
        Boolean isCoAuthor,
        Date createdAt,
        Date updatedAt,
        String createdBy
) {
}
