package fit.iuh.dto.request.innovation;

import fit.iuh.entity.enums.PhaseTypeEnum;
import fit.iuh.entity.enums.ReviewCouncilLevelEnum;

import java.util.Date;

public record InnovationPhaseRequest (
        String name,
        PhaseTypeEnum phaseTypeEnum,
        Date startDate,
        Date endDate,
        String description,
        ReviewCouncilLevelEnum reviewCouncilLevel,
        Integer phaseOrer,
        boolean isDeadline,
        boolean allowLateSubmission
){}
