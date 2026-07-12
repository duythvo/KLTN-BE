package fit.iuh.dto.response.innovation;

import fit.iuh.entity.enums.InnovationStatus;

import java.util.Date;

public record InnovationListResponse (
        String id,
        String innovationName,
        String authorName,
        String academicYear,
        String innovationRoundName,
        InnovationStatus status,
        boolean isCoAuthor,
        boolean isScore,
        Date createdAt,
        Date updatedAt
){}
