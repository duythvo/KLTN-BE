package fit.iuh.evaluation.service;

import fit.iuh.evaluation.dto.PersonalEligibilitySummaryDto;
import fit.iuh.evaluation.engine.dto.EligibilityResult;
import fit.iuh.evaluation.engine.dto.PersonalEvaluationSnapshot;

public interface EvaluationEligibilityService {
    PersonalEvaluationSnapshot buildPersonalSnapshot(String userId, String periodId);
    EligibilityResult evaluatePersonalLdtt(String userId, String periodId);
    EligibilityResult evaluatePersonalCstdcs(String userId, String periodId);
    PersonalEligibilitySummaryDto evaluatePersonalEligibility(String userId, String periodId);
}
