package fit.iuh.innovation.service.council;

import fit.iuh.innovation.dto.request.council.*;
import fit.iuh.innovation.dto.response.council.*;
import fit.iuh.shared.dto.response.PageResponse;
import java.util.List;
import org.springframework.data.domain.Pageable;

public interface CouncilService {
    CouncilScoringContext getScoringContext(String councilId, String innovationId);

    CouncilResponse createDepartmentCouncil(CouncilCreateRequest request);

    CouncilResponse createSchoolCouncil(CouncilCreateRequest request);

    CouncilResponse updateCouncil(String councilId, CouncilUpdateRequest request);

    CouncilResponse getCouncil(String councilId);

    PageResponse<CouncilResponse> getCouncils(
            String level,
            String departmentId,
            String roundId,
            String status,
            String keyword,
            Boolean active,
            Pageable pageable);

    PageResponse<CouncilResponse> getMyCouncils(Pageable pageable);

    PageResponse<CouncilResponse> getMyCouncils(
            Pageable pageable,
            String roundId,
            fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum level);

    PageResponse<CouncilResponse> getMyCouncils(
            Pageable pageable,
            String roundId,
            fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum level,
            String keyword,
            fit.iuh.innovation.entity.enums.CouncilStatus status);

    CouncilResponse addMember(String councilId, CouncilMemberCreateRequest request);

    CouncilResponse removeMember(String councilId, String userId);

    List<fit.iuh.innovation.service.council.CouncilDistributionService.Assignable>
            assignableInnovations(String councilId);

    List<CouncilInnovationResponse> assignInnovationsToCouncil(
            String councilId, CouncilAssignInnovationRequest request);

    void removeInnovationFromCouncil(String councilId, String innovationId);

    default PageResponse<CouncilInnovationResponse> getCouncilInnovations(
            String councilId, Pageable pageable, String keyword) {
        return getCouncilInnovations(councilId, pageable, keyword, null);
    }

    PageResponse<CouncilInnovationResponse> getCouncilInnovations(
            String councilId,
            Pageable pageable,
            String keyword,
            java.util.Collection<fit.iuh.innovation.entity.enums.InnovationStatus> statuses);

    List<CouncilResultResponse> getCouncilResults(String councilId);

    /** Kết quả các hội đồng đã đóng cùng cấp (lọc đợt / khoa; quản trị khoa chỉ thấy khoa mình). */
    fit.iuh.innovation.dto.response.council.CouncilResultsSummary resultsSummary(
            String level, String roundId, String departmentId, String keyword, String result);

    CouncilScoreResponse scoreInnovation(
            String councilId, String innovationId, CouncilScoreRequest request);

    CouncilResponse completeCouncil(String councilId);

    /**
     * Settles pending innovations of faculty councils whose time is over; returns how many were
     * settled.
     */
    /**
     * Nhắc thành viên còn thiếu phiếu khi còn ≤ 2 ngày tới hạn chấm (và người tạo hội đồng). Trả về
     * số thông báo.
     */
    int remindMissingScores(java.time.LocalDate today);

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
     * Voting is over for the round (announcement started / round ended): settles and closes its
     * school councils.
     */
    int settleSchoolCouncils(String roundId);

    CouncilDecisionResponse decideInnovation(
            String councilId, String innovationId, CouncilDecisionRequest request);

    CouncilDecisionResponse publishInnovation(String councilId, String innovationId);

    CouncilScoreResponse updateScore(
            String councilId, String innovationId, String scoreId, CouncilScoreRequest request);

    void deleteScore(String councilId, String innovationId, String scoreId);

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
     * Chia sáng kiến đang chờ (và, nếu yêu cầu, bài chưa ai chấm) đều vào các hội đồng đang hoạt
     * động.
     */
    /**
     * Chuyển tay một bài chưa ai chấm sang hội đồng khác cùng cấp / đợt (/ khoa), không vào hội
     * đồng có tác giả.
     */
    CouncilResponse moveInnovation(String councilId, String innovationId, String targetCouncilId);

    fit.iuh.innovation.dto.request.council.CouncilPlanning.DistributeResponse distributeInnovations(
            fit.iuh.innovation.dto.request.council.CouncilPlanning.DistributeRequest request);

    CouncilResponse deleteCouncil(String councilId);
}
