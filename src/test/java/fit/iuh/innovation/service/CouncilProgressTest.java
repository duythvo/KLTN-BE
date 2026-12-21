package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.dto.response.council.CouncilProgress;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.shared.entity.User;
import java.util.*;
import org.junit.jupiter.api.Test;

class CouncilProgressTest {
    Council council =
            Council.builder()
                    .id("c")
                    .reviewCouncilLevelEnum(ReviewCouncilLevelEnum.KHOA)
                    .status(CouncilStatus.IN_PROGRESS)
                    .councilMembers(new HashSet<>())
                    .build();

    CouncilMember member(String id) {
        var member =
                CouncilMember.builder()
                        .id(id)
                        .user(User.builder().id(id).build())
                        .council(council)
                        .build();
        council.getCouncilMembers().add(member);
        return member;
    }

    Innovation idea(String id, boolean scored) {
        return Innovation.builder().id(id).isScore(scored).build();
    }

    CouncilInnovation assignment(Innovation idea) {
        return CouncilInnovation.builder().council(council).innovation(idea).build();
    }

    ReviewScore score(Innovation idea, CouncilMember member, int value) {
        return ReviewScore.builder()
                .innovation(idea)
                .councilMember(member)
                .actualScore(value)
                .build();
    }

    @Test
    void countsThresholdIncompleteAndTrackingSeparately() {
        var a = member("a");
        var b = member("b");
        var passed = idea("passed", true);
        var rejected = idea("rejected", true);
        var pending = idea("pending", true);
        var tracked = idea("tracked", false);
        var progress =
                CouncilProgress.calculate(
                        council,
                        List.of(
                                assignment(passed),
                                assignment(rejected),
                                assignment(pending),
                                assignment(tracked)),
                        List.of(
                                score(passed, a, 79),
                                score(passed, b, 81),
                                score(rejected, a, 79),
                                score(rejected, b, 80),
                                score(pending, a, 100)));
        assertEquals(new CouncilProgress(1, 1, 1, 1), progress);
    }

    @Test
    void authorAndCoauthorScoresCountLikeOtherMembers() { // 2026-12-12: tác giả trong hội đồng
        // vẫn chấm
        var author = member("author");
        var coauthor = member("coauthor");
        var other = member("other");
        var idea = idea("idea", true);
        idea.setUser(author.getUser());
        idea.setCoInnovation(Set.of(CoInnovation.builder().user(coauthor.getUser()).build()));
        assertEquals(
                new CouncilProgress(0, 0, 1, 0),
                CouncilProgress.calculate(
                        council,
                        List.of(assignment(idea)),
                        List.of(score(idea, author, 100), score(idea, coauthor, 100))));
        assertEquals(
                new CouncilProgress(1, 0, 0, 0),
                CouncilProgress.calculate(
                        council,
                        List.of(assignment(idea)),
                        List.of(
                                score(idea, author, 100),
                                score(idea, coauthor, 100),
                                score(idea, other, 60))));
    }

    @Test
    void noEligibleMemberStaysPending() {
        var author = member("author");
        var idea = idea("idea", true);
        idea.setUser(author.getUser());
        assertEquals(
                new CouncilProgress(0, 0, 1, 0),
                CouncilProgress.calculate(council, List.of(assignment(idea)), List.of()));
    }

    @Test
    void schoolRejectionDoesNotRewriteClosedFacultyResult() {
        council.setStatus(CouncilStatus.COMPLETED);
        var idea = idea("idea", true);
        idea.setStatus(InnovationStatus.TRUONG_REJECTED);
        assertEquals(
                new CouncilProgress(1, 0, 0, 0),
                CouncilProgress.calculate(council, List.of(assignment(idea)), List.of()));
        idea.setStatus(InnovationStatus.KHOA_REJECTED);
        assertEquals(
                new CouncilProgress(0, 1, 0, 0),
                CouncilProgress.calculate(council, List.of(assignment(idea)), List.of()));
    }

    @Test
    void schoolCouncilCountsFullyScoredFailingIdeaAsRejectedNotPending() {
        council.setReviewCouncilLevelEnum(ReviewCouncilLevelEnum.TRUONG);
        var a = member("a");
        var b = member("b");
        var c = member("c");
        var failing = idea("failing", true);
        failing.setStatus(InnovationStatus.PENDING_TRUONG_REVIEW);
        var waiting = idea("waiting", true);
        waiting.setStatus(InnovationStatus.PENDING_TRUONG_REVIEW);
        var approved = idea("approved", true);
        approved.setStatus(InnovationStatus.TRUONG_APPROVED);
        assertEquals(
                new CouncilProgress(1, 1, 1, 0),
                CouncilProgress.calculate(
                        council,
                        List.of(assignment(failing), assignment(waiting), assignment(approved)),
                        List.of(
                                score(failing, a, 50),
                                score(failing, b, 50),
                                score(failing, c, 50),
                                score(waiting, a, 90))));
    }
}
