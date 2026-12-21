package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.entity.InnovationDecision;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.service.council.support.CouncilScoringRules;
import fit.iuh.innovation.service.innovation.InnovationListStage;
import fit.iuh.shared.exception.AppException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import tools.jackson.databind.ObjectMapper;

class InnovationListStageAndEvaluationTest {
    /** Every non-draft innovation is in exactly one tab of each page; drafts are in none. */
    @ParameterizedTest
    @EnumSource(InnovationListStage.Scope.class)
    void tabsOfAPageAreDisjointAndCoverEveryListedInnovation(InnovationListStage.Scope scope) {
        for (InnovationStatus status : InnovationStatus.values())
            for (boolean scored : new boolean[] {true, false}) {
                long tabs =
                        InnovationListStage.of(scope).stream()
                                .filter(s -> s.contains(status, scored))
                                .count();
                boolean reachable =
                        scored
                                || status
                                        == InnovationStatus
                                                .SUBMITTED; // tracking-only innovations stay
                // SUBMITTED
                if (status == InnovationStatus.DRAFT)
                    assertEquals(0, tabs, scope + " lists a draft");
                else if (reachable)
                    assertEquals(1, tabs, scope + " " + status + " scored=" + scored);
            }
    }

    @Test
    void facultyKeepsItsPendingWorkApartFromWhatWasForwardedToTheSchool() {
        var pending = InnovationListStage.of(InnovationListStage.Scope.FACULTY, "khoa-pending");
        var forwarded = InnovationListStage.of(InnovationListStage.Scope.FACULTY, "forwarded");
        assertTrue(pending.contains(InnovationStatus.PENDING_KHOA_REVIEW, true));
        assertFalse(pending.contains(InnovationStatus.KHOA_APPROVED, true));
        assertTrue(forwarded.contains(InnovationStatus.KHOA_APPROVED, true));
        assertTrue(forwarded.contains(InnovationStatus.FINAL_APPROVED, true));
        // a status filter outside the tab yields nothing instead of leaking rows from another tab
        assertTrue(pending.query("FINAL_APPROVED").isEmpty());
        assertEquals(1, pending.query("SUBMITTED").size());
        // one UI label may cover two statuses:
        // "KHOA_APPROVED,PENDING_TRUONG_REVIEW" = "Chờ Trường duyệt"
        assertEquals(2, forwarded.query("KHOA_APPROVED,PENDING_TRUONG_REVIEW").size());
        assertEquals(1, pending.query("SUBMITTED,FINAL_APPROVED").size());
        assertThrows(
                AppException.class,
                () -> InnovationListStage.of(InnovationListStage.Scope.SCHOOL, "forwarded"));
    }

    static InnovationRound round(int passing) {
        return InnovationRound.builder()
                .innovationDecision(InnovationDecision.builder().passingScore(passing).build())
                .build();
    }

    @Test
    void ratingFollowsTheTotalAndThePassingScore() {
        assertEquals("KHONG_DAT", CouncilScoringRules.rating(round(50), 49));
        assertEquals("DAT", CouncilScoringRules.rating(round(50), 50));
        assertEquals("TOT", CouncilScoringRules.rating(round(50), 80));
        assertEquals("XUAT_SAC", CouncilScoringRules.rating(round(50), 90));
        assertEquals("KHONG_DAT", CouncilScoringRules.rating(round(80), 79));
        assertEquals("TOT", CouncilScoringRules.rating(round(80), 80));
    }

    @Test
    void evaluationRequiresStrengthsWeaknessesAndRecommendations() {
        var json = new ObjectMapper();
        assertThrows(
                AppException.class,
                () ->
                        CouncilScoringRules.requireEvaluation(
                                json.readTree("{\"strengths\":\"a\",\"weaknesses\":\"b\"}")));
        assertThrows(
                AppException.class,
                () ->
                        CouncilScoringRules.requireEvaluation(
                                json.readTree(
                                        "{\"strengths\":\"a\",\"weaknesses\":\"  \",\"recommendations\":\"c\"}")));
        String longNote = "x".repeat(CouncilScoringRules.CRITERION_NOTE_MAX + 1);
        assertThrows(
                AppException.class,
                () ->
                        CouncilScoringRules.requireEvaluation(
                                json.readTree(
                                        "{\"strengths\":\"a\",\"weaknesses\":\"b\",\"recommendations\":\"c\",\"criteriaScores\":[{\"id\":\"x\",\"note\":\""
                                                + longNote
                                                + "\"}]}")));
        var content =
                json.readTree(
                        "{\"strengths\":\" a \",\"weaknesses\":\"b\",\"recommendations\":\"c\",\"criteriaScores\":[{\"id\":\"x\",\"note\":\"ok\"}]}");
        CouncilScoringRules.applyEvaluation(round(50), content, 85);
        assertEquals("TOT", content.get("rating").asString());
        assertEquals("a", content.get("strengths").asString());
    }
}
