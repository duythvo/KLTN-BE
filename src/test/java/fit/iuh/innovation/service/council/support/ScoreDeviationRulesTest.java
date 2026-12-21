package fit.iuh.innovation.service.council.support;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ScoreDeviationRulesTest {
    private static ScoreDeviationRules.Sheet s(String id, int total, int c1) {
        return new ScoreDeviationRules.Sheet(id, total, Map.of("c1", c1));
    }

    private static final List<ScoreDeviationRules.Criterion> CRITERIA =
            List.of(new ScoreDeviationRules.Criterion("c1", "Tính mới", 30));

    private static ScoreDeviationRules.Finding find(
            List<ScoreDeviationRules.Finding> all, String id) {
        return all.stream().filter(f -> f.sheetId().equals(id)).findFirst().orElseThrow();
    }

    @Test
    void outlierIsFlaggedAgainstTheCouncilMedian() {
        var all =
                ScoreDeviationRules.analyse(
                        List.of(s("a", 85, 25), s("b", 82, 24), s("c", 88, 26), s("d", 55, 25)),
                        CRITERIA,
                        15,
                        40,
                        80);
        assertTrue(find(all, "d").flagged());
        assertEquals(-28.5, find(all, "d").deviation(), 0.001); // trung vị cả hội đồng = 83.5
        assertFalse(
                find(all, "a").flagged(),
                "một phiếu quá tay không kéo lệch mốc so sánh của người khác");
        assertFalse(find(all, "b").flagged());
        assertFalse(find(all, "c").flagged());
        assertTrue(find(all, "d").flipsResult(), "trung bình 77.5 không đạt; bỏ phiếu d thì đạt");
    }

    @Test
    void withThreeSheetsOnlyTheOutlierIsFlagged() { // E2E 2026-12-08: [100, 100, 30] từng đánh
        // dấu cả ba phiếu
        var all =
                ScoreDeviationRules.analyse(
                        List.of(s("a", 100, 30), s("b", 100, 30), s("c", 30, 9)),
                        CRITERIA,
                        15,
                        40,
                        80);
        assertFalse(find(all, "a").flagged());
        assertFalse(find(all, "b").flagged());
        assertTrue(find(all, "c").flagged());
        assertEquals(-70, find(all, "c").deviation(), 0.001);
    }

    @Test
    void criterionGapAloneFlagsTheSheet() {
        var all =
                ScoreDeviationRules.analyse(
                        List.of(s("a", 80, 25), s("b", 82, 26), s("c", 81, 10)),
                        CRITERIA,
                        15,
                        40,
                        80);
        var c = find(all, "c");
        assertTrue(c.flagged());
        assertEquals(1, c.criteria().size());
        assertEquals("Tính mới", c.criteria().getFirst().name());
    }

    @Test
    void twoSheetsFarApartAreBothFlagged() {
        var all =
                ScoreDeviationRules.analyse(
                        List.of(s("a", 90, 25), s("b", 60, 25)), CRITERIA, 15, 40, 80);
        assertTrue(find(all, "a").flagged());
        assertTrue(find(all, "b").flagged());
    }

    @Test
    void sheetThatAloneFlipsThePassingResultIsReported() {
        var all =
                ScoreDeviationRules.analyse(
                        List.of(s("a", 84, 25), s("b", 83, 25), s("c", 70, 25)),
                        CRITERIA,
                        15,
                        40,
                        80);
        var c = find(all, "c");
        assertFalse(c.flagged(), "lệch 13.5 < ngưỡng 15");
        assertTrue(c.flipsResult(), "trung bình 79 không đạt; bỏ phiếu c thì đạt");
    }

    @Test
    void fewerThanTwoSheetsGiveNoFindings() {
        assertTrue(
                ScoreDeviationRules.analyse(List.of(s("a", 90, 25)), CRITERIA, 15, 40, 80)
                        .isEmpty());
    }

    @Test
    void medianOfEvenList() {
        assertEquals(2.5, ScoreDeviationRules.median(List.of(4.0, 1.0, 3.0, 2.0)), 1e-9);
    }
}
