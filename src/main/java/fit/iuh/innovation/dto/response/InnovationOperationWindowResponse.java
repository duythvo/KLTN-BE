package fit.iuh.innovation.dto.response;

import java.time.LocalDate;

public record InnovationOperationWindowResponse(
        String roundId,
        LocalDate serverDate,
        boolean submissionAllowed,
        boolean khoaScoringAllowed,
        boolean truongScoringAllowed,
        boolean publicationAllowed
) {}
