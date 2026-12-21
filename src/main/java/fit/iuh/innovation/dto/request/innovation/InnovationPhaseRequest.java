package fit.iuh.innovation.dto.request.innovation;

import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import java.util.Date;

/** Một giai đoạn của đợt: tên, loại, ngày, cấp hội đồng (giai đoạn Chấm), hạn chót và nộp trễ. */
public record InnovationPhaseRequest(
        String name,
        PhaseTypeEnum phaseTypeEnum,
        Date startDate,
        Date endDate,
        String description,
        ReviewCouncilLevelEnum reviewCouncilLevel,
        Integer phaseOrer,
        boolean isDeadline,
        boolean allowLateSubmission,
        /** Nộp trễ đến hết ngày này; bắt buộc khi allowLateSubmission. */
        Date lateSubmissionUntil) {
    public InnovationPhaseRequest(
            String name,
            PhaseTypeEnum phaseTypeEnum,
            Date startDate,
            Date endDate,
            String description,
            ReviewCouncilLevelEnum reviewCouncilLevel,
            Integer phaseOrer,
            boolean isDeadline,
            boolean allowLateSubmission) {
        this(
                name,
                phaseTypeEnum,
                startDate,
                endDate,
                description,
                reviewCouncilLevel,
                phaseOrer,
                isDeadline,
                allowLateSubmission,
                null);
    }
}
