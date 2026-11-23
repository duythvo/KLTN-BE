package fit.iuh.evaluation.service;

import fit.iuh.evaluation.dto.CreatePeriodRequest;
import fit.iuh.evaluation.dto.EndStageEarlyRequestDto;
import fit.iuh.evaluation.dto.PeriodResponseDto;
import fit.iuh.evaluation.dto.UpdatePeriodRequestDto;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.enums.PeriodStatus;

import java.util.List;

public interface EvaluationPeriodService {
    EvaluationPeriod getActivePeriod();
    EvaluationPeriod getPeriodById(String id);
    List<PeriodResponseDto> getAllPeriods();

    /** Paged list for the management table, newest first; CLOSED also covers ARCHIVED. */
    fit.iuh.shared.dto.response.PageResponse<PeriodResponseDto> searchPeriods(String keyword, fit.iuh.evaluation.entity.enums.PeriodStatus status, int page, int size);
    PeriodResponseDto createPeriod(CreatePeriodRequest request, String actorId);
    PeriodResponseDto updatePeriodStatus(String periodId, PeriodStatus status, String actorId);
    PeriodResponseDto endStageEarly(String periodId, EndStageEarlyRequestDto request, String actorId);
    PeriodResponseDto updatePeriod(String periodId, UpdatePeriodRequestDto request, String actorId);

    /** Xoá đợt nháp. */
    void deletePeriod(String periodId);
}
