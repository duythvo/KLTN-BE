package fit.iuh.evaluation.service;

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

    List<PersonalEvaluationResponseDto> getEvaluationsByDepartment(String periodId, String departmentId, String actorPersonalId);
}

