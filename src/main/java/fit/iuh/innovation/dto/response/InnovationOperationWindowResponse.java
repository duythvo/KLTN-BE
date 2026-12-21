package fit.iuh.innovation.dto.response;

import java.time.LocalDate;

/** Hôm nay đợt đang mở thao tác nào: nộp, chấm cấp Khoa, chấm cấp Trường, công bố. */
public record InnovationOperationWindowResponse(
        String roundId,
        LocalDate serverDate,
        boolean submissionAllowed,
        boolean khoaScoringAllowed,
        boolean truongScoringAllowed,
        boolean publicationAllowed) {}
