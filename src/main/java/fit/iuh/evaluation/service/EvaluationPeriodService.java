package fit.iuh.evaluation.service;

import fit.iuh.evaluation.dto.CreatePeriodRequest;
import fit.iuh.evaluation.dto.PeriodResponseDto;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.enums.PeriodStatus;

import java.util.List;

public interface EvaluationPeriodService {
    EvaluationPeriod getActivePeriod();
    EvaluationPeriod getPeriodById(String id);
    List<PeriodResponseDto> getAllPeriods();
    PeriodResponseDto createPeriod(CreatePeriodRequest request, String actorId);
    PeriodResponseDto updatePeriodStatus(String periodId, PeriodStatus status, String actorId);
}
