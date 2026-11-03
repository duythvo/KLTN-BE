package fit.iuh.evaluation.engine.dto;

import fit.iuh.evaluation.engine.enums.AwardTitle;

import java.util.List;
import java.util.Map;

/**
 * Kết quả thẩm định điều kiện thi đua trả về từ Pure Function Eligibility Engine.
 */
public record EligibilityResult(
        AwardTitle awardTitle,
        boolean eligible,
        List<String> failedReasons,
        Map<String, Object> metrics
) {
    public static EligibilityResult success(AwardTitle title, Map<String, Object> metrics) {
        return new EligibilityResult(title, true, List.of(), metrics);
    }

    public static EligibilityResult failure(AwardTitle title, List<String> reasons, Map<String, Object> metrics) {
        return new EligibilityResult(title, false, reasons, metrics);
    }
}

