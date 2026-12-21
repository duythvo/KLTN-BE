package fit.iuh.innovation.dto.request.innovation;

import java.util.List;

/** Một tiêu chí chấm (mục cha): tên, điểm tối đa, chế độ SUM / LEVEL và các mục con. */
public record ScoringCriteriaRequest(
        String name,
        Integer maxScore,
        List<SubCriteriaReqquest> subCriteriaRequests,
        String scoringMode) {
    public ScoringCriteriaRequest(
            String name, Integer maxScore, List<SubCriteriaReqquest> children) {
        this(name, maxScore, children, "SUM");
    }
}
