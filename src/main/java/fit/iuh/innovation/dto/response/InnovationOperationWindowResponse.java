package fit.iuh.dto.response;

import java.time.LocalDate;

public record InnovationOperationWindowResponse(
        String roundId,
        LocalDate serverDate,
        boolean submissionAllowed,
        boolean khoaScoringAllowed,
        boolean truongScoringAllowed
) {}
