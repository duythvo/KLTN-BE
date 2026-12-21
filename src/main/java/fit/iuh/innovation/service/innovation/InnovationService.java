package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.dto.request.innovation.InnovationCreateRequest;
import fit.iuh.innovation.dto.response.InnovationRoundResponse;
import fit.iuh.innovation.dto.response.innovation.InnovationResponse;
import fit.iuh.innovation.dto.response.innovation.InnovationStatisticsResponse;
import fit.iuh.shared.dto.response.PageResponse;
import org.springframework.data.domain.Pageable;

public interface InnovationService {
    InnovationResponse createInnovation(InnovationCreateRequest request);

    InnovationResponse submitInnovation(String innovationId);

    PageResponse<InnovationResponse> getMyInnovations(
            Pageable pageable, String status, String keyword);

    PageResponse<InnovationResponse> getMyInnovations(
            Pageable pageable, String status, String keyword, String roundId, String scoreType);

    InnovationResponse getInnovationById(String innovationId);

    InnovationResponse updateInnovation(String innovationId, InnovationCreateRequest request);

    /**
     * Người đang đăng nhập (tác giả) còn sửa được hồ sơ: bản nháp, hoặc đã nộp mà còn trong hạn
     * nộp.
     */
    boolean canEdit(String innovationId);

    /**
     * Id các bài đã nộp của người đang đăng nhập còn sửa được (còn hạn nộp, chưa gán hội đồng) — để
     * danh sách chỉ hiện nút Sửa đúng bài.
     */
    java.util.Set<String> editableSubmittedIds();

    InnovationStatisticsResponse getStatistics();

    InnovationRoundResponse checkInnovationRound();

    /** One tab of the faculty (own department) or school list; drafts are never included. */
    PageResponse<InnovationResponse> getStageInnovations(
            fit.iuh.innovation.service.innovation.InnovationListStage.Scope scope,
            String stage,
            Pageable pageable,
            String departmentId,
            String roundId,
            String status,
            String keyword);

    /** Number of innovations in each tab of the faculty (own department) or school list. */
    java.util.Map<String, Long> getStageCounts(
            fit.iuh.innovation.service.innovation.InnovationListStage.Scope scope,
            String departmentId,
            String roundId);

    /** Every round currently accepting submissions (the author picks one when several are open). */
    java.util.List<InnovationRoundResponse> getAcceptingRounds();

    void deleteInnovation(String innovationId);

    PageResponse<InnovationResponse> getDepartmentInnovations(
            Pageable pageable, String roundId, String status, String keyword);

    PageResponse<InnovationResponse> getAllInnovations(
            Pageable pageable, String departmentId, String roundId, String status, String keyword);
}
