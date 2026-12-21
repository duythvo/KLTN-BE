package fit.iuh.innovation.service.council;

import fit.iuh.innovation.dto.request.council.*;
import fit.iuh.innovation.dto.response.council.*;
import fit.iuh.shared.dto.response.PageResponse;
import java.util.List;
import org.springframework.data.domain.Pageable;

/**
 * Nghiệp vụ Hội đồng thẩm định sáng kiến (cấp Khoa và cấp Trường).
 *
 * <p>Gồm: lập hội đồng (đơn lẻ hoặc chia nhiều hội đồng), quản lý thành viên, phân công sáng kiến,
 * chấm điểm theo bộ tiêu chí của đợt, xử lý phiếu chấm lệch, kết luận và các tác vụ định kỳ (nhắc
 * chấm, tự chốt khi hết hạn).
 */
public interface CouncilService {
    /**
     * Dữ liệu màn hình chấm điểm của thành viên: sáng kiến, bộ tiêu chí, phiếu của mình và cảnh báo
     * (nếu là tác giả).
     */
    CouncilScoringContext getScoringContext(String councilId, String innovationId);

    /** Tạo hội đồng cấp Khoa; lịch làm việc phải nằm trong giai đoạn Chấm của khoa/đợt. */
    CouncilResponse createDepartmentCouncil(CouncilCreateRequest request);

    /** Tạo hội đồng cấp Trường; lịch làm việc phải nằm trong giai đoạn Chấm cấp Trường của đợt. */
    CouncilResponse createSchoolCouncil(CouncilCreateRequest request);

    /** Cập nhật tên, lịch làm việc hoặc trạng thái hội đồng. */
    CouncilResponse updateCouncil(String councilId, CouncilUpdateRequest request);

    /** Chi tiết một hội đồng (thành viên, sáng kiến, tiến độ chấm). */
    CouncilResponse getCouncil(String councilId);

    /**
     * Danh sách hội đồng có phân trang, lọc theo cấp, khoa, đợt, trạng thái, từ khóa và còn hoạt
     * động hay không.
     *
     * <p>Admin/Phòng QLKH thấy tất cả; người khác chỉ thấy hội đồng mình là thành viên hoặc (nếu là
     * quản trị viên khoa) hội đồng của khoa mình.
     */
    PageResponse<CouncilResponse> getCouncils(
            String level,
            String departmentId,
            String roundId,
            String status,
            String keyword,
            Boolean active,
            Pageable pageable);

    /** Các hội đồng mà người đang đăng nhập là thành viên. */
    PageResponse<CouncilResponse> getMyCouncils(Pageable pageable);

    /** Các hội đồng của người đang đăng nhập, lọc thêm theo đợt và cấp. */
    PageResponse<CouncilResponse> getMyCouncils(
            Pageable pageable,
            String roundId,
            fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum level);

    /** Các hội đồng của người đang đăng nhập, lọc theo đợt, cấp, từ khóa và trạng thái. */
    PageResponse<CouncilResponse> getMyCouncils(
            Pageable pageable,
            String roundId,
            fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum level,
            String keyword,
            fit.iuh.innovation.entity.enums.CouncilStatus status);

    /**
     * Thêm thành viên; chỉ chọn được giảng viên đang hoạt động (xem {@link CouncilEligibility}).
     */
    CouncilResponse addMember(String councilId, CouncilMemberCreateRequest request);

    /** Bỏ một thành viên khỏi hội đồng. */
    CouncilResponse removeMember(String councilId, String userId);

    /**
     * Sáng kiến đang chờ và chưa thuộc hội đồng nào cùng cấp trong đợt, để chọn tay vào hội đồng;
     * kèm số tác giả / thành viên cùng khoa đang ngồi trong hội đồng (để cảnh báo).
     */
    List<fit.iuh.innovation.service.council.CouncilDistributionService.Assignable>
            assignableInnovations(String councilId);

    /** Gán thêm sáng kiến vào hội đồng. */
    List<CouncilInnovationResponse> assignInnovationsToCouncil(
            String councilId, CouncilAssignInnovationRequest request);

    /**
     * Gỡ sáng kiến khỏi hội đồng: xóa luôn các phiếu chấm của sáng kiến trong hội đồng này, trả
     * trạng thái về trước khi vào hội đồng (Đã nộp / Khoa đã duyệt); hội đồng hết bài thì về trạng
     * thái Mới.
     */
    void removeInnovationFromCouncil(String councilId, String innovationId);

    /** Sáng kiến của hội đồng, không lọc trạng thái. */
    default PageResponse<CouncilInnovationResponse> getCouncilInnovations(
            String councilId, Pageable pageable, String keyword) {
        return getCouncilInnovations(councilId, pageable, keyword, null);
    }

    /** Sáng kiến của hội đồng có phân trang, lọc theo từ khóa và trạng thái. */
    PageResponse<CouncilInnovationResponse> getCouncilInnovations(
            String councilId,
            Pageable pageable,
            String keyword,
            java.util.Collection<fit.iuh.innovation.entity.enums.InnovationStatus> statuses);

    /** Tổng hợp điểm từng sáng kiến của hội đồng: số phiếu hợp lệ, tổng điểm và điểm trung bình. */
    List<CouncilResultResponse> getCouncilResults(String councilId);

    /** Kết quả các hội đồng đã đóng cùng cấp (lọc đợt / khoa; quản trị khoa chỉ thấy khoa mình). */
    fit.iuh.innovation.dto.response.council.CouncilResultsSummary resultsSummary(
            String level, String roundId, String departmentId, String keyword, String result);

    /** Thành viên nộp phiếu chấm; tổng điểm do server tính lại từ điểm từng tiêu chí. */
    CouncilScoreResponse scoreInnovation(
            String councilId, String innovationId, CouncilScoreRequest request);

    /**
     * Đóng hội đồng bằng tay: chốt Đạt/Không đạt các sáng kiến đang chờ (yêu cầu đủ phiếu và không
     * còn phiếu lệch chưa xử lý). Hội đồng Khoa đóng xong thì chuyển bài đạt lên cấp Trường.
     */
    CouncilResponse completeCouncil(String councilId);

    /**
     * Nhắc thành viên còn thiếu phiếu khi còn ≤ 2 ngày tới hạn chấm (và người tạo hội đồng). Trả về
     * số thông báo.
     */
    int remindMissingScores(java.time.LocalDate today);

    /**
     * Chốt các sáng kiến còn treo của những hội đồng Khoa đã hết thời gian làm việc. Trả về số sáng
     * kiến được chốt.
     */
    int concludeExpiredKhoaCouncils(java.time.LocalDate today);

    /**
     * Lưới an toàn hằng ngày cho bài nộp trễ: sáng kiến đã nộp chưa có hội đồng Khoa được chia vào
     * hội đồng Khoa đang mở của khoa (khi khoa đang trong giai đoạn Chấm). Trả số bài đã đưa vào.
     */
    int placeWaitingInnovations(java.time.LocalDate today);

    /**
     * Khoa kết thúc Chấm: chốt mọi hội đồng Khoa đang mở của khoa theo phiếu đã có, bài đạt chuyển
     * lên cấp Trường.
     */
    int concludeFacultyCouncils(String roundId, String departmentId);

    /**
     * Hết thời gian chấm/biểu quyết cấp Trường của đợt (tới giai đoạn Công bố hoặc đợt kết thúc):
     * chốt kết quả và đóng các hội đồng Trường của đợt. Trả về số sáng kiến được chốt.
     */
    int settleSchoolCouncils(String roundId);

    /**
     * Chốt Đạt/Không đạt cho một sáng kiến của hội đồng đã đóng — giữ để tương thích quy trình cũ
     * (hội đồng đóng nhưng còn bài chờ xác nhận). Yêu cầu mọi thành viên đã chấm.
     */
    CouncilDecisionResponse decideInnovation(
            String councilId, String innovationId, CouncilDecisionRequest request);

    /**
     * Không còn dùng: luôn báo lỗi. Sáng kiến được công bố tự động khi đợt tới giai đoạn Công bố.
     */
    CouncilDecisionResponse publishInnovation(String councilId, String innovationId);

    /**
     * Thành viên sửa phiếu của chính mình: tính lại tổng điểm và xếp loại, phân tích lại phiếu
     * lệch, tự chốt sáng kiến khi đã đủ phiếu.
     */
    CouncilScoreResponse updateScore(
            String councilId, String innovationId, String scoreId, CouncilScoreRequest request);

    /** Thành viên xóa phiếu của chính mình; phân tích lại phiếu lệch của sáng kiến. */
    void deleteScore(String councilId, String innovationId, String scoreId);

    /** Toàn bộ phiếu chấm của một sáng kiến trong hội đồng. */
    List<CouncilScoreResponse> getInnovationScores(String councilId, String innovationId);

    /** Phiếu chấm lệch + độ lệch hệ thống từng thành viên (người quản lý hội đồng). */
    CouncilDeviationResponse getDeviations(String councilId);

    /** Yêu cầu thành viên chấm lại phiếu lệch (bắt buộc lý do; thông báo cho thành viên). */
    CouncilScoreResponse requestRescore(String councilId, String scoreId, String reason);

    /** Chấp nhận phiếu lệch (bắt buộc lý do). */
    CouncilScoreResponse acceptDeviation(String councilId, String scoreId, String reason);

    /** Đề xuất chia giảng viên + sáng kiến thành nhiều hội đồng (không ghi dữ liệu). */
    fit.iuh.innovation.dto.request.council.CouncilPlanning.PlanResponse planCouncils(
            fit.iuh.innovation.dto.request.council.CouncilPlanning.PlanRequest request);

    /** Tạo nhiều hội đồng theo phương án đã xem trước. */
    List<CouncilResponse> createCouncils(
            fit.iuh.innovation.dto.request.council.CouncilPlanning.BatchRequest request);

    /**
     * Chuyển tay một bài chưa ai chấm sang hội đồng khác cùng cấp / đợt (/ khoa), không vào hội
     * đồng có tác giả.
     */
    CouncilResponse moveInnovation(String councilId, String innovationId, String targetCouncilId);

    /**
     * Chia sáng kiến đang chờ (và, nếu yêu cầu, bài chưa ai chấm) đều vào các hội đồng đang hoạt
     * động.
     */
    fit.iuh.innovation.dto.request.council.CouncilPlanning.DistributeResponse distributeInnovations(
            fit.iuh.innovation.dto.request.council.CouncilPlanning.DistributeRequest request);

    /**
     * Hủy hội đồng (xóa mềm: chuyển sang Đã hủy, giữ nguyên thành viên/phân công/điểm). Các sáng
     * kiến của hội đồng được chia sang các hội đồng cùng cấp còn hoạt động.
     */
    CouncilResponse deleteCouncil(String councilId);
}
