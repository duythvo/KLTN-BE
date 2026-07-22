package fit.iuh.dto.request.council;

import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.JsonNode;

public record CouncilScoreRequest(
        @NotNull(message = "Điểm thực tế không được để trống")
        Integer actualScore,

        String scoreLevel,

        JsonNode content
) {
}