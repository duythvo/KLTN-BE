package fit.iuh.dto.response;

import fit.iuh.entity.enums.PhaseTypeEnum;
import fit.iuh.entity.enums.ReviewCouncilLevelEnum;

import java.util.Date;

public record InnovationPhaseResponse(
        String id,
        String name,
        Date startDate,
        Date endDate,
        ReviewCouncilLevelEnum reviewCouncilLevel,
        PhaseTypeEnum phaseType,
        String description,
        Integer phaseOrder,
        boolean isDeadline,
        boolean deadline,
        boolean allowLateSubmission
) {}
