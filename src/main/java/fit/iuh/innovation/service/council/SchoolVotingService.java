package fit.iuh.innovation.service.council;

import fit.iuh.innovation.dto.request.innovation.SchoolDecisionRequest;
import fit.iuh.innovation.dto.response.council.*;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.repository.council.*;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.*;
import java.util.*;

/**
 * Biểu quyết cấp Trường theo cơ chế cũ (Đồng ý/Không đồng ý, đạt khi ≥ 50% thành viên đồng ý).
 *
 * <p>Chỉ còn dùng cho hội đồng Trường đã có phiếu trước 2026-12-08; hội đồng Trường mới chấm điểm
 * theo bộ tiêu chí (xem {@link CouncilService}).
 */
public interface SchoolVotingService {
    /**
     * Tổng hợp phiếu của một sáng kiến cho người đang xem (thành viên hội đồng hoặc Phòng QLKH).
     *
     * @throws AppException {@code UNAUTHORIZED} khi người xem không thuộc hội đồng và không phải
     *     QLKH
     */
    SchoolVoteSummary summary(String councilId, String innovationId);

    /**
     * Thành viên bỏ phiếu (mỗi người một lần, không sửa); "Không đồng ý" bắt buộc có lý do.
     *
     * <p>Sau mỗi phiếu, sáng kiến chuyển ngay sang Trường duyệt/Trường không duyệt nếu kết quả đã
     * chắc chắn.
     */
    SchoolVoteSummary vote(String councilId, String innovationId, SchoolDecisionRequest request);

    /**
     * Tổng hợp phiếu cho nhiều sáng kiến của một hội đồng (một truy vấn, dùng cho trang danh sách).
     */
    Map<String, SchoolVoteSummary> summaries(Council council, List<Innovation> ideas, User viewer);

    /**
     * Hết thời gian biểu quyết: chốt các hồ sơ còn treo theo phiếu đã có rồi đóng hội đồng.
     *
     * @return số hồ sơ được chốt
     */
    int settle(Council council);

    /** Chặn sửa danh sách thành viên hội đồng Trường sau khi đã có phiếu đầu tiên. */
    void requireEditableRoster(Council council);

    /**
     * Tự đưa vào hội đồng Trường các sáng kiến đã được Khoa thông qua mà chưa thuộc hội đồng Trường
     * nào của đợt.
     */
    void assignEligible(Council council);

    /**
     * Hội đồng Trường còn dùng cơ chế bỏ phiếu cũ (đã có phiếu Đồng ý/Không đồng ý trước
     * 2026-12-08). Hội đồng Trường mới chấm điểm theo bộ tiêu chí như Hội đồng Khoa.
     */
    boolean legacyVoting(Council council);
}
