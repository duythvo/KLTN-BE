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
    PartyCellReviewResponseDto submitPartyCellReview(PartyCellReviewRequestDto request, String reviewerPersonalId);
    PersonalEvaluationResponseDto returnEvaluation(String evaluationId, String reason, String actorPersonalId);
    List<PersonalEvaluationResponseDto> getEvaluationsByDepartment(String periodId, String departmentId);
    List<PersonalEvaluationResponseDto> getEvaluationsForPartyCell(String periodId, String partyCellId);
}

