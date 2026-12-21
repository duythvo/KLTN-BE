package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.dto.response.ScoringCriteriaResponse;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.repository.council.*;
import fit.iuh.innovation.service.council.*;
import fit.iuh.shared.exception.*;
import java.util.*;
import tools.jackson.databind.JsonNode;

/**
 * Kết quả xét duyệt của một sáng kiến cho trang chi tiết: theo từng hội đồng đã chấm, gồm phiếu
 * từng thành viên, điểm trung bình, tiến độ và người xem có được chấm / bỏ phiếu không.
 */
public interface InnovationReviewService {
    /** Phiếu của một thành viên hội đồng. */
    public record Member(
            String memberId,
            String userId,
            String name,
            String role,
            boolean eligible,
            boolean submitted,
            Integer score,
            Boolean approved,
            String comment,
            JsonNode content,
            Date updatedAt,
            /** Yêu cầu chấm lại / chấp nhận phiếu lệch (cũ → mới); rỗng với tác giả. */
            List<DeviationEvent> deviationEvents) {}

    /** action: RESCORE_REQUESTED | DEVIATION_ACCEPTED; reason chỉ có ở lần gần nhất. */
    public record DeviationEvent(String action, Date at, String reason) {}

    /**
     * Kết quả của một hội đồng đối với sáng kiến. {@code provisional}: chưa chốt, điểm có thể còn
     * thay đổi.
     */
    public record Group(
            String councilId,
            String councilName,
            String level,
            String status,
            int passingScore,
            Double averageScore,
            int eligibleCount,
            int submittedCount,
            boolean provisional,
            int yes,
            int no,
            boolean canScore,
            boolean canVote,
            List<ScoringCriteriaResponse> criteria,
            List<Member> members,
            /**
             * Hội đồng Trường bỏ phiếu cũ (true) hay chấm điểm (false — mặc định từ 2026-12-08).
             */
            boolean voting) {}

    /** Tiến độ chấm của sáng kiến ở hội đồng hiện tại (dùng cho cột "Điểm" trong danh sách). */
    public record Progress(
            String innovationId,
            String councilName,
            int submittedCount,
            int eligibleCount,
            Double averageScore,
            boolean provisional) {}

    /** Tiến độ chấm của nhiều sáng kiến (tối đa 100, kiểm tra quyền xem từng bài). */
    List<Progress> progress(List<String> ids);

    /** Kết quả xét duyệt theo từng hội đồng của một sáng kiến (kiểm tra quyền xem). */
    List<Group> reviews(String id);
}
