package fit.iuh.innovation.dto.response;

import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import java.util.Date;

/** Một giai đoạn của đợt trả về cho giao diện. */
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
        boolean allowLateSubmission,
        Date lateSubmissionUntil) {}
