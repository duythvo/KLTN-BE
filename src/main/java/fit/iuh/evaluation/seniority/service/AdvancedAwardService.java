package fit.iuh.evaluation.seniority.service;

import fit.iuh.evaluation.seniority.dto.AdvancedAwardCheckResultDto;
import fit.iuh.evaluation.seniority.dto.HistoricalAwardDto;

import java.util.List;

public interface AdvancedAwardService {

    AdvancedAwardCheckResultDto evaluateAdvancedAwards(String userId, String currentAcademicYear);

    List<AdvancedAwardCheckResultDto> getAllEligibleCandidates(String currentAcademicYear);

    List<HistoricalAwardDto> getHistoricalAwards(String userId);

    HistoricalAwardDto addHistoricalAward(HistoricalAwardDto dto, String actorId);

    void deleteHistoricalAward(String id, String actorId);

    void seedSampleHistoricalAwards(String userId, String actorId);
}

