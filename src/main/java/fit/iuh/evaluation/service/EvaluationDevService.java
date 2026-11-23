package fit.iuh.evaluation.service;

import java.util.Map;

public interface EvaluationDevService {
    String seedDepartmentEvaluations(String departmentCode, String periodId);

    /** Sinh hồ sơ kê khai đã nộp cho các khoa (mã cách nhau dấu phẩy); người đã nộp thì bỏ qua. */
    String seedDeclarations(String departmentCodes, String periodId);
    String ensureDepartmentStaff(String departmentCode);
    String seedPartyReviews(String partyCellCode, String periodId);
    String seedUnitVotingAndMeeting(String departmentCode, String periodId);
    String resetMyEvaluationDraft(String personalId, String periodId);
    Map<String, Object> getDepartmentSeedSummary(String departmentCode, String periodId);
}
