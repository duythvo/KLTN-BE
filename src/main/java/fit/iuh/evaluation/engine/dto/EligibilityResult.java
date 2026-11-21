package fit.iuh.evaluation.engine.dto;

import fit.iuh.evaluation.engine.enums.AwardTitle;
import fit.iuh.evaluation.engine.enums.CstdcsBasis;
import fit.iuh.evaluation.engine.enums.EligibilityStatus;

import java.util.List;
import java.util.Map;

/**
 * Kết quả thẩm định điều kiện thi đua trả về từ Pure Function Eligibility Engine.
 *
 * @param status         ELIGIBLE / INELIGIBLE / PENDING_DATA
 * @param eligible       giữ để tương thích API cũ: {@code status == ELIGIBLE}
 * @param failedReasons  các tiêu chuẩn bị vi phạm (kèm trích dẫn trang CV 882)
 * @param pendingReasons dữ liệu còn thiếu khiến chưa thể kết luận
 * @param basis          căn cứ thành tích (chỉ dùng cho CSTĐCS khi đạt hoặc đang chờ dữ liệu), có thể null
 */
public record EligibilityResult(
        AwardTitle awardTitle,
        EligibilityStatus status,
        boolean eligible,
        List<String> failedReasons,
        List<String> pendingReasons,
        Map<String, Object> metrics,
        CstdcsBasis basis
) {
    public static EligibilityResult of(AwardTitle title, List<String> failedReasons, List<String> pendingReasons,
                                       Map<String, Object> metrics, CstdcsBasis basis) {
        EligibilityStatus status = !failedReasons.isEmpty() ? EligibilityStatus.INELIGIBLE
                : !pendingReasons.isEmpty() ? EligibilityStatus.PENDING_DATA
                : EligibilityStatus.ELIGIBLE;
        return new EligibilityResult(title, status, status == EligibilityStatus.ELIGIBLE,
                List.copyOf(failedReasons),
                status == EligibilityStatus.INELIGIBLE ? List.of() : List.copyOf(pendingReasons),
                metrics, status == EligibilityStatus.INELIGIBLE ? null : basis);
    }

    public static EligibilityResult success(AwardTitle title, Map<String, Object> metrics) {
        return of(title, List.of(), List.of(), metrics, null);
    }

    public static EligibilityResult failure(AwardTitle title, List<String> reasons, Map<String, Object> metrics) {
        return of(title, reasons, List.of(), metrics, null);
    }

    public boolean isIneligible() {
        return status == EligibilityStatus.INELIGIBLE;
    }

    public boolean isPending() {
        return status == EligibilityStatus.PENDING_DATA;
    }
}
