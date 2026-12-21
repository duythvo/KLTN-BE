package fit.iuh.innovation.dto.response.council;

import java.util.List;

public record CouncilScoringContext(
        List<Criterion> criteria,
        CouncilScoreResponse ownScore,
        boolean canScore,
        String blockedReason,
        int passingScore,
        /** Cảnh báo không chặn (vd. người chấm là tác giả của bài). */
        String warning) {
    public CouncilScoringContext(
            List<Criterion> criteria, CouncilScoreResponse own, boolean can, String reason) {
        this(criteria, own, can, reason, 80, null);
    }

    public CouncilScoringContext(
            List<Criterion> criteria,
            CouncilScoreResponse own,
            boolean can,
            String reason,
            int passing) {
        this(criteria, own, can, reason, passing, null);
    }

    public record Criterion(
            String id, String name, Integer maxScore, String scoringMode, List<Child> subCriteria) {
        public Criterion(String id, String name, Integer max, List<Child> children) {
            this(id, name, max, "SUM", children);
        }
    }

    public record Child(String id, String name, Integer maxScore) {}
}
