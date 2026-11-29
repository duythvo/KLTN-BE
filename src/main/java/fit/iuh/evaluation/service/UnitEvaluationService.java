package fit.iuh.evaluation.service;

import fit.iuh.evaluation.dto.UnitEvaluationRequestDto;
import fit.iuh.evaluation.dto.UnitEvaluationResponseDto;
import fit.iuh.evaluation.dto.UnitPrecheckSummaryDto;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;

import java.util.List;

public interface UnitEvaluationService {

    /** Mức xếp loại đơn vị vượt trần do kỷ luật → lý do; null nếu hợp lệ. */
    String ratingCapViolation(String periodId, String departmentId, fit.iuh.evaluation.engine.enums.AnnualEvaluationRating proposed);

    UnitEvaluationResponseDto getUnitEvaluation(String periodId, String departmentId, String actorPersonalId);

    UnitEvaluationResponseDto saveDraft(UnitEvaluationRequestDto request, String actorPersonalId);

    UnitEvaluationResponseDto submitUnitEvaluation(UnitEvaluationRequestDto request, String actorPersonalId);

    UnitEvaluationResponseDto appraiseUnitEvaluation(
            String id,
            Double appraisalScore,
            AnnualEvaluationRating appraisalRating,
            String appraisalComment,
            String actorPersonalId
    );

    UnitEvaluationResponseDto returnUnitEvaluation(String id, String reason, String actorPersonalId);

    UnitPrecheckSummaryDto getUnitPrecheckSummary(String periodId, String departmentId);

    /** Điền trần xếp loại do kỷ luật (không lưu trong DB) vào phiếu đơn vị. */
    void fillRatingCap(fit.iuh.evaluation.entity.UnitEvaluation eval);

    List<UnitEvaluationResponseDto> getUnitEvaluationsByPeriod(String periodId);
}

