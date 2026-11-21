package fit.iuh.evaluation.service;

import fit.iuh.evaluation.dto.PersonalEligibilitySummaryDto;
import fit.iuh.evaluation.engine.dto.EligibilityResult;
import fit.iuh.evaluation.engine.dto.PersonalEvaluationSnapshot;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;

public interface EvaluationEligibilityService {
    PersonalEvaluationSnapshot buildPersonalSnapshot(String userId, String periodId);
    EligibilityResult evaluatePersonalLdtt(String userId, String periodId);
    EligibilityResult evaluatePersonalCstdcs(String userId, String periodId);
    PersonalEligibilitySummaryDto evaluatePersonalEligibility(String userId, String periodId);

    /**
     * Thẩm định LĐTT + CSTĐCS kèm lưới 12 tháng.
     *
     * @param ratingOverride mức xếp loại năm dùng thay cho mức đã lưu trong hồ sơ (ví dụ khi cán bộ đang sửa form);
     *                       null để dùng mức đã lưu
     */
    PersonalEligibilitySummaryDto evaluatePersonalEligibility(String userId, String periodId, AnnualEvaluationRating ratingOverride);

    /** Như trên cho nhiều người một lượt (người → mức xếp loại dùng để xét, null = mức tự xếp loại). */
    java.util.Map<String, PersonalEligibilitySummaryDto> evaluatePersonalEligibilityMany(String periodId, java.util.Map<String, AnnualEvaluationRating> ratingByUser);
}
