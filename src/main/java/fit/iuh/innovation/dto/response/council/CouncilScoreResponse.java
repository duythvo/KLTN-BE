package fit.iuh.innovation.dto.response.council;

import java.util.Date;
import tools.jackson.databind.JsonNode;

/** Một phiếu chấm trả về cho giao diện (kèm trạng thái lệch). */
public record CouncilScoreResponse(
        String id,
        String innovationId,
        String innovationName,
        String councilMemberId,
        String councilMemberName,
        Integer actualScore,
        String scoreLevel,
        JsonNode content,
        Date createdAt,
        /** NONE / FLAGGED / RESCORE_REQUESTED / ACCEPTED / EXPIRED */
        String deviationStatus,
        Double deviationValue,
        JsonNode deviationDetail,
        String deviationReason,
        Integer rescoreCount) {
    public CouncilScoreResponse(
            String id,
            String innovationId,
            String innovationName,
            String councilMemberId,
            String councilMemberName,
            Integer actualScore,
            String scoreLevel,
            JsonNode content,
            Date createdAt) {
        this(
                id,
                innovationId,
                innovationName,
                councilMemberId,
                councilMemberName,
                actualScore,
                scoreLevel,
                content,
                createdAt,
                "NONE",
                null,
                null,
                null,
                0);
    }
}
