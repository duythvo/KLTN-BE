package fit.iuh.dto.response;

import fit.iuh.entity.enums.InnovationStatus;

import java.util.Date;

public record InnovationRoundResponse (
        String name,
        InnovationStatus innovationStatus,
        Date startDate,
        Date endDate
){}
