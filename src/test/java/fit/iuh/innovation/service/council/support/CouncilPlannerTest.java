package fit.iuh.innovation.service.council.support;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.service.council.impl.CouncilDistributionServiceImpl;
import java.util.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class CouncilPlannerTest {
    private static CouncilPlanner.Person p(String id, String dept) {
        return new CouncilPlanner.Person(id, id, dept, dept);
    }

    private static CouncilPlanner.Item i(String id, String author, String dept) {
        return new CouncilPlanner.Item(id, id, Set.of(author), Set.of(dept));
    }

    @Test
    void membersAreSplitEvenlyAndDepartmentsAreMixed() {
        List<CouncilPlanner.Person> people = new ArrayList<>();
        IntStream.range(0, 6).forEach(n -> people.add(p("a" + n, "A")));
        IntStream.range(0, 5).forEach(n -> people.add(p("b" + n, "B")));
        var groups = CouncilPlanner.splitMembers(people, 3, Map.of());
        IntSummaryStatistics sizes = groups.stream().mapToInt(List::size).summaryStatistics();
        assertTrue(sizes.getMax() - sizes.getMin() <= 1);
        assertEquals(11, groups.stream().mapToInt(List::size).sum());
        for (var g : groups)
            assertTrue(
                    g.stream().anyMatch(x -> x.departmentId().equals("A"))
                            && g.stream().anyMatch(x -> x.departmentId().equals("B")));
    }

    @Test
    void innovationsAreBalancedAndNeverGoToTheirAuthorsCouncilWhenAvoidable() {
        var c1 =
                new CouncilPlanner.Slot(
                        "c1", List.of(p("u1", "A"), p("u2", "A"), p("u3", "B")), List.of());
        var c2 =
                new CouncilPlanner.Slot(
                        "c2", List.of(p("u4", "A"), p("u5", "B"), p("u6", "B")), List.of());
        List<CouncilPlanner.Item> items = new ArrayList<>();
        for (int n = 0; n < 7; n++)
            items.add(i("x" + n, n % 2 == 0 ? "u1" : "u5", n % 2 == 0 ? "A" : "B"));
        var result = CouncilPlanner.assign(List.of(c1, c2), items, false);
        int a = result.bySlot().get("c1").size(), b = result.bySlot().get("c2").size();
        assertEquals(7, a + b);
        assertTrue(Math.abs(a - b) <= 1);
        // bài của u1 không vào c1 (u1 ngồi ở c1) khi c2 còn chỗ; bài của u5 không vào c2
        long conflicts =
                result.bySlot().values().stream()
                        .flatMap(List::stream)
                        .filter(pl -> pl.authorConflicts() > 0)
                        .count();
        assertTrue(conflicts <= 1, "chỉ được xung đột khi trần tải buộc phải vậy");
    }

    @Test
    void schoolLevelPrefersCouncilsWithoutColleaguesOfTheAuthor() {
        var mostlyA =
                new CouncilPlanner.Slot(
                        "c1", List.of(p("u1", "A"), p("u2", "A"), p("u3", "C")), List.of());
        var mostlyB =
                new CouncilPlanner.Slot(
                        "c2", List.of(p("u4", "B"), p("u5", "B"), p("u6", "C")), List.of());
        var result =
                CouncilPlanner.assign(
                        List.of(mostlyA, mostlyB),
                        List.of(i("ideaA", "x", "A"), i("ideaB", "y", "B")),
                        true);
        assertEquals("ideaA", result.bySlot().get("c2").getFirst().itemId());
        assertEquals("ideaB", result.bySlot().get("c1").getFirst().itemId());
        assertTrue(result.warnings().isEmpty());
    }

    @Test
    void authorInTheOnlyCouncilIsWarnedButStillCountsAsReviewer() {
        var small =
                new CouncilPlanner.Slot(
                        "c1", List.of(p("u1", "A"), p("u2", "A"), p("u3", "A")), List.of());
        var result = CouncilPlanner.assign(List.of(small), List.of(i("x", "u1", "A")), false);
        assertEquals(3, result.bySlot().get("c1").getFirst().eligibleReviewers());
        assertEquals(1, result.bySlot().get("c1").getFirst().authorConflicts());
        assertTrue(result.warnings().getFirst().contains("vẫn được chấm"));
    }

    @Test
    void fixedAssignmentsCountTowardsTheLoad() {
        var busy =
                new CouncilPlanner.Slot(
                        "c1",
                        List.of(p("u1", "A"), p("u2", "A"), p("u3", "A")),
                        List.of("old1", "old2"));
        var free =
                new CouncilPlanner.Slot(
                        "c2", List.of(p("u4", "A"), p("u5", "A"), p("u6", "A")), List.of());
        var result =
                CouncilPlanner.assign(
                        List.of(busy, free), List.of(i("n1", "z", "A"), i("n2", "z", "A")), false);
        assertEquals(2, result.bySlot().get("c2").size());
    }

    @Test
    void suggestedCountRespectsPeopleAndLoad() {
        assertEquals(3, CouncilPlanner.suggestedCount(23, 30)); // tối đa 10 bài / hội đồng
        assertEquals(1, CouncilPlanner.suggestedCount(5, 30));
        assertEquals(1, CouncilPlanner.suggestedCount(0, 30)); // cấp Trường lúc chưa có bài
        assertEquals(2, CouncilPlanner.suggestedCount(35, 6)); // chỉ đủ người cho 2 hội đồng
        assertEquals(1, CouncilPlanner.suggestedCount(35, 2));
        assertEquals(4, CouncilPlanner.suggestedCount(35, 0)); // chưa biết số người
    }

    @Test
    void suggestedPeoplePrefersNonAuthors() {
        List<CouncilPlanner.Person> people = new ArrayList<>();
        IntStream.range(0, 12).forEach(n -> people.add(p("u" + n, n % 2 == 0 ? "A" : "B")));
        // u0..u3 có bài: u0 3 bài, u1 2 bài, u2 1 bài, u3 1 bài
        Map<String, Integer> authored = Map.of("u0", 3, "u1", 2, "u2", 1, "u3", 1);
        var picked = CouncilPlanner.suggestedPeople(people, authored, 2);
        assertEquals(10, picked.size());
        assertTrue(picked.containsAll(List.of("u4", "u5", "u6", "u7", "u8", "u9", "u10", "u11")));
        assertTrue(picked.containsAll(List.of("u2", "u3")));
        assertFalse(picked.contains("u0"));
        assertEquals(4, CouncilPlanner.suggestedPeople(people.subList(0, 4), Map.of(), 2).size());
    }

    @Test
    void planUsesEverySelectedPersonNearlyEvenly() {
        List<CouncilPlanner.Person> people = new ArrayList<>();
        IntStream.range(0, 10).forEach(n -> people.add(p("u" + n, n % 2 == 0 ? "A" : "B")));
        var sizes =
                CouncilPlanner.splitMembers(people, 3, Map.of()).stream()
                        .map(List::size)
                        .sorted(Comparator.reverseOrder())
                        .toList();
        assertEquals(List.of(4, 3, 3), sizes);
    }

    @Test
    void addingACouncilMovesOnlyEnoughUntouchedInnovationsToBalance() {
        // 1 hội đồng cũ đang giữ 20 bài chưa ai chấm,
        // lập thêm 1 hội đồng mới → mỗi bên 10, chỉ chuyển đúng 10 bài
        var old =
                new CouncilPlanner.Slot(
                        "old", List.of(p("u1", "A"), p("u2", "A"), p("u3", "A")), List.of());
        var fresh =
                new CouncilPlanner.Slot(
                        "new", List.of(p("u4", "A"), p("u5", "A"), p("u6", "A")), List.of());
        List<CouncilPlanner.Item> items = new ArrayList<>();
        Map<String, String> current = new HashMap<>();
        for (int n = 0; n < 20; n++) {
            items.add(i("x" + n, "outsider", "B"));
            current.put("x" + n, "old");
        }
        var result = CouncilPlanner.assign(List.of(old, fresh), items, false, current);
        assertEquals(10, result.bySlot().get("old").size());
        assertEquals(10, result.bySlot().get("new").size());
    }

    @Test
    void scoredInnovationsStayAndNewCouncilTakesTheRest() {
        // hội đồng cũ đã chấm 6 bài (cố định) + 6 bài chưa chấm;
        // thêm hội đồng mới → mới nhận 6, cũ giữ 6 đã chấm
        var old =
                new CouncilPlanner.Slot(
                        "old",
                        List.of(p("u1", "A"), p("u2", "A"), p("u3", "A")),
                        IntStream.range(0, 6).mapToObj(n -> "s" + n).toList());
        var fresh =
                new CouncilPlanner.Slot(
                        "new", List.of(p("u4", "A"), p("u5", "A"), p("u6", "A")), List.of());
        List<CouncilPlanner.Item> items = new ArrayList<>();
        Map<String, String> current = new HashMap<>();
        for (int n = 0; n < 6; n++) {
            items.add(i("x" + n, "outsider", "B"));
            current.put("x" + n, "old");
        }
        var result = CouncilPlanner.assign(List.of(old, fresh), items, false, current);
        assertEquals(0, result.bySlot().get("old").size());
        assertEquals(6, result.bySlot().get("new").size());
    }

    @Test
    void newCouncilCountAccountsForExistingCouncils() {
        assertEquals(
                1,
                CouncilDistributionServiceImpl.newCouncils(0, 1, 9),
                "0 bài vẫn lập được 1 hội đồng");
        assertEquals(
                2,
                CouncilDistributionServiceImpl.newCouncils(30, 1, 15),
                "30 bài, đã có 1 → thêm 2");
        assertEquals(
                1,
                CouncilDistributionServiceImpl.newCouncils(30, 1, 4),
                "chỉ 4 người → tối đa 1 hội đồng");
        assertEquals(
                1,
                CouncilDistributionServiceImpl.newCouncils(8, 2, 9),
                "đã đủ hội đồng vẫn gợi ý ít nhất 1");
    }
}
