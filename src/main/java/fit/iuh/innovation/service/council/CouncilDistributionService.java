package fit.iuh.innovation.service.council;

import fit.iuh.innovation.dto.request.council.CouncilPlanning.*;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.service.council.support.CouncilPlanner;
import fit.iuh.shared.exception.AppException;
import java.util.*;

/**
 * Nối {@link CouncilPlanner} với dữ liệu: đề xuất phương án, phân bổ sáng kiến vào các hội đồng
 * đang hoạt động.
 */
public interface CouncilDistributionService {

    // ── Đề xuất ─────────────────────────────────────────────────────────────

    /**
     * Đề xuất phương án chia hội đồng (chỉ tính toán, không ghi dữ liệu).
     *
     * <p>Hai bước trên giao diện:
     *
     * <ol>
     *   <li>Chưa chọn giảng viên ({@code userIds} rỗng): trả danh sách ứng viên chưa ngồi hội đồng
     *       cùng cấp trong đợt, số hội đồng gợi ý và những người được chọn sẵn.
     *   <li>Đã chọn giảng viên: chia người vào {@code councilCount} hội đồng (kiểu "rắn"), chia
     *       sáng kiến (bài chưa có hội đồng + bài chưa ai chấm ở hội đồng đang hoạt động) cho đều,
     *       đề xuất Chủ tịch / Thư ký, kèm chỉ số công bằng và cảnh báo.
     * </ol>
     *
     * @throws AppException {@code DEPARTMENT_NOT_EXISTED} khi lập cấp Khoa mà thiếu khoa; {@code
     *     INVALID_REQUEST} khi chọn dưới 3 người hoặc số hội đồng không đủ 3 người mỗi hội đồng
     */
    PlanResponse plan(PlanRequest request);

    // ── Phân bổ vào hội đồng đang hoạt động ─────────────────────────────────

    /**
     * Phân bổ các sáng kiến đang chờ hội đồng (chưa gán) vào các hội đồng đang hoạt động cùng
     * cấp/đợt (/khoa). {@code rebalance}: cũng xếp lại những bài đã gán nhưng chưa có phiếu nào, để
     * tải các hội đồng đều nhau.
     */
    DistributeResponse distribute(
            String roundId,
            ReviewCouncilLevelEnum level,
            String departmentId,
            boolean rebalance,
            String actor);

    /**
     * {@code notifyNew}: báo thành viên hội đồng khi nhận thêm bài mới (bài nộp trễ đưa vào hội
     * đồng đang chấm).
     */
    DistributeResponse distribute(
            String roundId,
            ReviewCouncilLevelEnum level,
            String departmentId,
            boolean rebalance,
            String actor,
            boolean notifyNew);

    /** {@code held}: bài chờ không được tự chia lần này (người dùng đã gỡ khỏi phương án). */
    DistributeResponse distribute(
            String roundId,
            ReviewCouncilLevelEnum level,
            String departmentId,
            boolean rebalance,
            String actor,
            boolean notifyNew,
            java.util.Set<String> held);

    /**
     * Chuyển các bài đang ở hội đồng cũ (chưa ai chấm) sang hội đồng chỉ định — dùng khi lưu phương
     * án có hội đồng mới. Bài đã có phiếu hoặc không thuộc hội đồng đang hoạt động thì bỏ qua. Trả
     * số bài đã chuyển.
     */
    int move(
            String roundId,
            ReviewCouncilLevelEnum level,
            String departmentId,
            Map<String, Council> targets,
            String actor);

    /**
     * Sáng kiến chưa thuộc hội đồng nào cùng cấp trong đợt — để chọn tay vào {@code council}; kèm
     * cảnh báo tác giả ngồi trong hội đồng.
     */
    record Assignable(
            String innovationId,
            String innovationName,
            String authorName,
            String departmentName,
            boolean isScore,
            int authorMembers,
            int sameDepartmentMembers) {}

    /**
     * Danh sách cho hộp thoại "Thêm sáng kiến" của {@code council}, kèm số tác giả và (cấp Trường)
     * số thành viên cùng khoa đang ngồi trong hội đồng.
     */
    List<Assignable> assignable(Council council);
}
