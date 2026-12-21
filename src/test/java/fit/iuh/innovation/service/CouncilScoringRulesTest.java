package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.service.council.support.CouncilScoringRules;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import tools.jackson.databind.ObjectMapper;

class CouncilScoringRulesTest {
    private final ObjectMapper json = new ObjectMapper();

    private ScoringCriteria criterion(String id, int max, SubCriteria... children) {
        return ScoringCriteria.builder()
                .id(id)
                .name(id)
                .maxScore(max)
                .subCriteria(Set.of(children))
                .build();
    }

    private InnovationRound round() {
        return InnovationRound.builder()
                .innovationDecision(
                        InnovationDecision.builder()
                                .scoringCriteria(
                                        Set.of(
                                                criterion(
                                                        "a",
                                                        40,
                                                        SubCriteria.builder()
                                                                .id("a1")
                                                                .name("a1")
                                                                .maxScore(20)
                                                                .build(),
                                                        SubCriteria.builder()
                                                                .id("a2")
                                                                .name("a2")
                                                                .maxScore(20)
                                                                .build()),
                                                criterion("b", 60)))
                                .build())
                .build();
    }

    @Test
    void acceptsDifferentParentDistributionsAndChildrenBelowParentMaximum() {
        assertDoesNotThrow(
                () ->
                        CouncilScoringRules.validateDefinition(
                                List.of(
                                        criterion("a", 30),
                                        criterion("b", 40),
                                        criterion("c", 30))));
        assertDoesNotThrow(
                () ->
                        CouncilScoringRules.validateDefinition(
                                List.of(
                                        criterion("a", 20),
                                        criterion("b", 20),
                                        criterion("c", 40),
                                        criterion("d", 20))));
        var definition =
                List.of(
                        criterion(
                                "a", 40, SubCriteria.builder().name("child").maxScore(25).build()),
                        criterion("b", 60));
        assertDoesNotThrow(() -> CouncilScoringRules.validateDefinition(definition));
        assertThrows(
                AppException.class,
                () -> CouncilScoringRules.validateDefinition(List.of(criterion("a", 99))));
        assertThrows(
                AppException.class,
                () ->
                        CouncilScoringRules.validateDefinition(
                                List.of(
                                        criterion(
                                                "a",
                                                40,
                                                SubCriteria.builder()
                                                        .name("child")
                                                        .maxScore(41)
                                                        .build()),
                                        criterion("b", 60))));
    }

    @Test
    void calculatesParentFromChildrenAndKeepsComment() {
        var content =
                json.readTree(
                        """
                {"criteriaScores":[{"id":"a","subCriteriaScores":[{"id":"a1","score":15},{"id":"a2","score":20}]},
                 {"id":"b","score":50}],"comment":"Review"}
                """);
        assertEquals(85, CouncilScoringRules.total(round(), content));
        assertEquals("Review", content.get("comment").asString());
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "null",
                "[]",
                "{}",
                "{\"criteriaScores\":[{\"id\":\"b\",\"score\":-1}]}",
                "{\"criteriaScores\":[{\"id\":\"a\",\"subCriteriaScores\":[{\"id\":\"a1\",\"score\":21},{\"id\":\"a2\",\"score\":0}]},{\"id\":\"b\",\"score\":0}]}",
                "{\"criteriaScores\":[{\"id\":\"a\",\"subCriteriaScores\":[{\"id\":\"a1\",\"score\":0}]},{\"id\":\"b\",\"score\":0}]}",
                "{\"criteriaScores\":[{\"id\":\"b\",\"score\":1},{\"id\":\"b\",\"score\":1}]}",
                "{\"criteriaScores\":[{\"id\":\"other-round\",\"score\":0}]}"
            })
    void rejectsMissingDuplicateUnknownAndOutOfRangeScores(String content) {
        assertThrows(
                AppException.class,
                () -> CouncilScoringRules.total(round(), json.readTree(content)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "101", "1.5", "\"1\"", "null", "2147483648"})
    void rejectsInvalidLeafScore(String value) {
        var round =
                InnovationRound.builder()
                        .innovationDecision(InnovationRoundTestFixtures.scoringDecision())
                        .build();
        assertThrows(
                AppException.class,
                () ->
                        CouncilScoringRules.total(
                                round,
                                json.readTree(
                                        "{\"criteriaScores\":[{\"id\":\"criterion\",\"score\":"
                                                + value
                                                + "}]}")));
    }

    @Test
    void levelsChooseOneAlternativeAndCannotSubmitForgedPoints() {
        var rule =
                criterion(
                        "a",
                        100,
                        SubCriteria.builder().id("low").name("Low").maxScore(0).build(),
                        SubCriteria.builder().id("high").name("High").maxScore(100).build());
        rule.setScoringMode("LEVEL");
        var round =
                InnovationRound.builder()
                        .innovationDecision(
                                InnovationDecision.builder()
                                        .scoringCriteria(Set.of(rule))
                                        .passingScore(90)
                                        .build())
                        .build();
        assertEquals(
                100,
                CouncilScoringRules.total(
                        round,
                        json.readTree(
                                "{\"criteriaScores\":[{\"id\":\"a\",\"selectedLevelId\":\"high\"}]}")));
        assertEquals(
                0,
                CouncilScoringRules.total(
                        round,
                        json.readTree(
                                "{\"criteriaScores\":[{\"id\":\"a\",\"selectedLevelId\":\"low\"}]}")));
        for (String entry :
                List.of(
                        "{\"id\":\"a\",\"score\":100}",
                        "{\"id\":\"a\",\"selectedLevelId\":\"foreign\"}",
                        "{\"id\":\"a\",\"selectedLevelId\":\"high\",\"score\":100}"))
            assertThrows(
                    AppException.class,
                    () ->
                            CouncilScoringRules.total(
                                    round, json.readTree("{\"criteriaScores\":[" + entry + "]}")));
        assertFalse(
                CouncilScoringRules.passes(
                        round, List.of(ReviewScore.builder().actualScore(89).build())));
        assertTrue(
                CouncilScoringRules.passes(
                        round,
                        List.of(
                                ReviewScore.builder().actualScore(89).build(),
                                ReviewScore.builder().actualScore(91).build())));
    }

    @Test
    void onlyEligibleMembersCountEvenWhenOldSelfScoresExist() {
        var author = User.builder().id("author").personalId("author-pid").build();
        var coauthor = User.builder().id("coauthor").build();
        var reviewer = User.builder().id("reviewer").build();
        var innovation =
                Innovation.builder()
                        .user(author)
                        .coInnovation(Set.of(CoInnovation.builder().user(coauthor).build()))
                        .build();
        var authorMember = CouncilMember.builder().id("ma").user(author).build();
        var coauthorMember = CouncilMember.builder().id("mc").user(coauthor).build();
        var reviewerMember = CouncilMember.builder().id("mr").user(reviewer).build();
        var council =
                Council.builder()
                        .councilMembers(Set.of(authorMember, coauthorMember, reviewerMember))
                        .build();
        var scores =
                List.of(
                        ReviewScore.builder().councilMember(authorMember).actualScore(100).build(),
                        ReviewScore.builder()
                                .councilMember(coauthorMember)
                                .actualScore(100)
                                .build(),
                        ReviewScore.builder()
                                .councilMember(reviewerMember)
                                .actualScore(79)
                                .build());
        // từ 2026-12-12: tác giả / đồng tác giả trong hội đồng vẫn chấm và được tính (chỉ cảnh báo)
        assertTrue(CouncilScoringRules.isAuthor(innovation, author));
        assertTrue(CouncilScoringRules.isAuthor(innovation, coauthor));
        assertFalse(CouncilScoringRules.isAuthor(innovation, reviewer));
        assertEquals(
                Set.of("ma", "mc", "mr"), CouncilScoringRules.eligibleMembers(council, innovation));
        assertEquals(3, CouncilScoringRules.eligibleScores(council, innovation, scores).size());
        assertDoesNotThrow(() -> CouncilScoringRules.requireComplete(council, innovation, scores));
        assertThrows(
                AppException.class,
                () ->
                        CouncilScoringRules.requireComplete(
                                council, innovation, scores.subList(0, 2)));
        council.setCouncilMembers(Set.of(authorMember, coauthorMember));
        assertDoesNotThrow(() -> CouncilScoringRules.requireComplete(council, innovation, scores));
    }
}
