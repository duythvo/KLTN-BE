package fit.iuh.innovation.dto.response.council;

import java.util.Date;
import java.util.List;
import tools.jackson.databind.JsonNode;

/** Phiếu chấm lệch của một hội đồng và độ lệch hệ thống của từng thành viên. */
public record CouncilDeviationResponse(
        int threshold, int criterionPct, List<Sheet> sheets, List<MemberBias> members) {
    /**
     * detail:
     * {"median":..,"flipsResult":..,"criteria":[{"name","score","median","gap","maxScore"}]}
     */
    public record Sheet(
            String scoreId,
            String innovationId,
            String innovationName,
            String memberUserId,
            String memberName,
            Integer actualScore,
            Double deviation,
            JsonNode detail,
            String status,
            String reason,
            String resolvedBy,
            Date resolvedAt,
            Integer rescoreCount) {}

    /**
     * Độ lệch trung bình (có dấu) so với trung vị hội đồng trên mọi bài đủ phiếu: âm = chấm chặt,
     * dương = chấm lỏng.
     */
    public record MemberBias(
            String memberUserId,
            String memberName,
            int sheets,
            double averageDeviation,
            int flagged) {}
}
