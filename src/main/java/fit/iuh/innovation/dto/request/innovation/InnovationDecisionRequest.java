package fit.iuh.innovation.dto.request.innovation;

import java.util.Date;
import java.util.List;

/**
 * Cấu hình bộ quy tắc chấm của đợt / thư viện: thông tin quyết định, điểm đạt, ngưỡng lệch, tiêu
 * chí.
 */
public record InnovationDecisionRequest(
        String decisionNumber,
        Integer yearDecision,
        Date issuedDate,
        String title,
        String contentGuide,
        List<ScoringCriteriaRequest> scoringCriteriaRequests,
        Integer passingScore,
        String sourceDecisionId,
        /**
         * Ngưỡng chấm lệch: |điểm − trung vị người khác| ≥ ngưỡng (thang 100). null: giữ / mặc định
         * 15.
         */
        Integer deviationThreshold,
        /** Ngưỡng lệch theo tiêu chí, % điểm tối đa của tiêu chí. null: giữ / mặc định 40. */
        Integer criterionDeviationPct) {
    public InnovationDecisionRequest(
            String number,
            Integer year,
            Date date,
            String title,
            String guide,
            List<ScoringCriteriaRequest> criteria,
            Integer passingScore,
            String sourceDecisionId) {
        this(
                number,
                year,
                date,
                title,
                guide,
                criteria,
                passingScore,
                sourceDecisionId,
                null,
                null);
    }

    public InnovationDecisionRequest(
            String number,
            Integer year,
            Date date,
            String title,
            String guide,
            List<ScoringCriteriaRequest> criteria) {
        this(number, year, date, title, guide, criteria, 80, null);
    }
}
//
