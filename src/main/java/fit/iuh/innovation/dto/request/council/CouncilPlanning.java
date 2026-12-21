package fit.iuh.innovation.dto.request.council;

import fit.iuh.innovation.entity.enums.CouncilRole;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.Date;
import java.util.List;

/** Đề xuất chia hội đồng, tạo hàng loạt và phân bổ sáng kiến (xem {@code CouncilPlanner}). */
public final class CouncilPlanning {
    private CouncilPlanning() {}

    /**
     * @param userIds giảng viên tham gia — hệ thống chia HẾT số người này (các hội đồng lệch nhau
     *     tối đa 1 người); trống: chỉ trả danh sách ứng viên, chưa chia
     * @param councilCount số hội đồng (null: hệ thống đề xuất)
     */
    public record PlanRequest(
            @NotNull ReviewCouncilLevelEnum level,
            @NotBlank String roundId,
            String departmentId,
            List<String> userIds,
            Integer councilCount) {}

    public record PlannedMember(
            String userId,
            String fullName,
            String personalId,
            String departmentName,
            CouncilRole role,
            int sheets) {}

    public record PlannedInnovation(
            String innovationId,
            String innovationName,
            String departmentName,
            int authorConflicts,
            int sameDepartmentMembers,
            int eligibleReviewers,
            List<String> authorIds) {}

    public record PlannedCouncil(
            String key,
            String name,
            List<PlannedMember> members,
            List<PlannedInnovation> innovations) {}

    /** Chỉ số công bằng của phương án. */
    public record Fairness(
            int minInnovations,
            int maxInnovations,
            int minSheets,
            int maxSheets,
            int authorConflicts,
            int sameDepartmentConflicts,
            int underReviewed) {}

    public record Candidate(
            String userId,
            String fullName,
            String personalId,
            String departmentName,
            int authored) {}

    /**
     * @param suggestedUserIds giảng viên hệ thống chọn sẵn (ưu tiên người không có sáng kiến); chỉ
     *     có khi chưa gửi userIds
     */
    /** Người đã ngồi hội đồng khác cùng cấp trong đợt — hiện mờ, không chọn được. */
    public record Seated(
            String userId, String fullName, String departmentName, String councilName) {}

    /**
     * @param maxCouncils số bài đang chờ (≥ 1) — trần của số hội đồng gợi ý, không chặn người dùng
     * @param minPerCouncil / maxPerCouncil số người mỗi hội đồng (3–7)
     */
    public record PlanResponse(
            int suggestedCouncilCount,
            int councilCount,
            int innovationCount,
            List<Candidate> candidates,
            List<String> suggestedUserIds,
            List<PlannedCouncil> councils,
            Fairness fairness,
            List<String> warnings,
            List<Seated> seated,
            int maxCouncils,
            int minPerCouncil,
            int maxPerCouncil) {}

    public record BatchMember(@NotBlank String userId, @NotNull CouncilRole role) {}

    public record BatchCouncil(
            @NotBlank String name,
            @NotEmpty @Valid List<BatchMember> members,
            List<String> innovationIds) {}

    /**
     * Tạo nhiều hội đồng cùng lúc (cùng cấp, cùng đợt, cùng lịch); sáng kiến gán theo phương án đã
     * xem trước.
     */
    public record BatchRequest(
            @NotNull ReviewCouncilLevelEnum level,
            @NotBlank String roundId,
            String departmentId,
            Date startDate,
            Date endDate,
            @NotEmpty @Valid List<BatchCouncil> councils,
            /**
             * Bài người dùng gỡ khỏi phương án ("chưa xếp"): không tự chia khi tạo, thêm sau ở
             * trang hội đồng.
             */
            List<String> heldInnovationIds) {
        public BatchRequest(
                ReviewCouncilLevelEnum level,
                String roundId,
                String departmentId,
                Date startDate,
                Date endDate,
                List<BatchCouncil> councils) {
            this(level, roundId, departmentId, startDate, endDate, councils, null);
        }
    }

    /**
     * Phân bổ sáng kiến chưa có hội đồng (và, nếu {@code rebalance}, các bài chưa ai chấm) vào các
     * hội đồng đang hoạt động.
     */
    public record DistributeRequest(
            @NotNull ReviewCouncilLevelEnum level,
            @NotBlank String roundId,
            String departmentId,
            Boolean rebalance) {}

    public record DistributeResponse(int assigned, int moved, List<String> warnings) {}
}
