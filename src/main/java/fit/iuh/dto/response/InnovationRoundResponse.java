package fit.iuh.dto.response;

import fit.iuh.entity.enums.InnovationRoundStatus;

import java.util.Date;

public record InnovationRoundResponse (
        String id,
        String name,
        String academicYear,
        Date startDate,
        Date endDate,
        String description,
        Integer phaseCount,
        Integer criteriaCount,
        InnovationRoundStatus innovationRoundStatus
){}
