package fit.iuh.evaluation.service;

import fit.iuh.evaluation.dto.PartyCellReviewRequestDto;
import fit.iuh.evaluation.dto.PartyCellReviewResponseDto;
import fit.iuh.evaluation.dto.PersonalEvaluationRequestDto;
import fit.iuh.evaluation.dto.PersonalEvaluationResponseDto;

import java.util.List;

public interface PersonalEvaluationService {
    PersonalEvaluationResponseDto getMyEvaluation(String periodId, String actorPersonalId);
    PersonalEvaluationResponseDto saveDraft(PersonalEvaluationRequestDto request, String actorPersonalId);
    PersonalEvaluationResponseDto submitEvaluation(PersonalEvaluationRequestDto request, String actorPersonalId);
    PersonalEvaluationResponseDto getEvaluationById(String evaluationId, String actorPersonalId);

    /** Object key bản scan chữ ký nộp hộ, sau khi kiểm tra quyền xem (chủ hồ sơ, người nộp hộ, vai trò duyệt hồ sơ). */
    String getProxySignatureKey(String evaluationId, String actorPersonalId);
    PartyCellReviewResponseDto submitPartyCellReview(PartyCellReviewRequestDto request, String reviewerPersonalId);
    PersonalEvaluationResponseDto returnEvaluation(String evaluationId, String reason, String actorPersonalId);

    /** Trưởng đơn vị duyệt hồ sơ: hồ sơ vào danh sách bình xét thi đua cá nhân (UNIT_APPROVED). */
    PersonalEvaluationResponseDto approveEvaluation(String evaluationId, String actorPersonalId);

    /** Duyệt hàng loạt; hồ sơ không duyệt được bị bỏ qua kèm lý do. */
    fit.iuh.evaluation.dto.ApproveBatchResultDto approveEvaluations(List<String> evaluationIds, String actorPersonalId);
    List<PersonalEvaluationResponseDto> getEvaluationsByDepartment(String periodId, String departmentId, String actorPersonalId);
    List<PersonalEvaluationResponseDto> getEvaluationsForPartyCell(String periodId, String partyCellId, String actorPersonalId);
}

