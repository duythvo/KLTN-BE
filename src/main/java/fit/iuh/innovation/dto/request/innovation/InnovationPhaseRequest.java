package fit.iuh.innovation.dto.request.innovation;

import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;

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
