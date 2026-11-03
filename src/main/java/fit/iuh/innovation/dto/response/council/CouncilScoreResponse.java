package fit.iuh.innovation.dto.response.council;

import tools.jackson.databind.JsonNode;

import java.util.Date;

public record CouncilScoreResponse(
        String id,
        String innovationId,
        String innovationName,
        String councilMemberId,
        String councilMemberName,
        Integer actualScore,
        String scoreLevel,
        JsonNode content,
        Date createdAt
) {
}