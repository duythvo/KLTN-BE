package fit.iuh.evaluation.service;

import java.util.Map;

public interface EvaluationDevService {
    String seedDepartmentEvaluations(String departmentCode, String periodId);
    String ensureDepartmentStaff(String departmentCode);
    String seedPartyReviews(String partyCellCode, String periodId);
    String seedUnitVotingAndMeeting(String departmentCode, String periodId);
    String resetMyEvaluationDraft(String personalId, String periodId);
    Map<String, Object> getDepartmentSeedSummary(String departmentCode, String periodId);
}
