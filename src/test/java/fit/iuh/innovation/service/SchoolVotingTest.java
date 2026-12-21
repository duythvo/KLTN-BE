package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.dto.request.innovation.SchoolDecisionRequest;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.repository.AdminAuditRepository;
import fit.iuh.innovation.repository.council.*;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.council.SchoolVotingService;
import fit.iuh.innovation.service.council.impl.SchoolVotingServiceImpl;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.repository.user.UserRepository;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class SchoolVotingTest {
    CouncilRepository councils = mock(CouncilRepository.class);
    CouncilInnovationRepository assignments = mock(CouncilInnovationRepository.class);
    InnovationRepository ideas = mock(InnovationRepository.class);
    SchoolVoteRepository votes = mock(SchoolVoteRepository.class);
    UserRepository users = mock(UserRepository.class);
    AdminAuditRepository audit = mock(AdminAuditRepository.class);
    SchoolVotingService service =
            new SchoolVotingServiceImpl(councils, assignments, ideas, votes, users, audit);
    Council council;
    Innovation idea;
    List<CouncilMember> members;
    List<Review> ballots = new ArrayList<>();

    @BeforeEach
    void setup() {
        var round = InnovationRoundTestFixtures.scoring(ReviewCouncilLevelEnum.TRUONG);
        council =
                Council.builder()
                        .id("c")
                        .status(CouncilStatus.IN_PROGRESS)
                        .innovationRound(round)
                        .reviewCouncilLevelEnum(ReviewCouncilLevelEnum.TRUONG)
                        .councilMembers(new HashSet<>())
                        .build();
        idea =
                Innovation.builder()
                        .id("i")
                        .isScore(true)
                        .status(InnovationStatus.PENDING_TRUONG_REVIEW)
                        .user(User.builder().id("author").build())
                        .innovationRound(round)
                        .build();
        members = new ArrayList<>();
        for (int n = 0; n < 5; n++) {
            var member =
                    CouncilMember.builder()
                            .id("m" + n)
                            .user(User.builder().id("u" + n).personalId("u" + n).build())
                            .council(council)
                            .build();
            members.add(member);
            council.getCouncilMembers().add(member);
        }
        when(councils.lockById("c")).thenReturn(Optional.of(council));
        when(assignments.findByCouncil_IdAndInnovation_Id("c", "i"))
                .thenReturn(Optional.of(CouncilInnovation.builder().innovation(idea).build()));
        when(assignments.hasCompletedFacultyReview("i")).thenReturn(true);
        when(votes.findVotes("c", "i")).thenReturn(ballots);
        // các test dưới là hội đồng Trường bỏ phiếu cũ (đã có phiếu trước 2026-12-08)
        when(votes.hasVotes("c")).thenReturn(true);
        login(4);
    }

    void login(int n) {
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken("u" + n, "test"));
        when(users.findByPersonalId("u" + n)).thenReturn(Optional.of(members.get(n).getUser()));
    }

    void ballot(int n, boolean yes) {
        ballots.add(
                Review.builder()
                        .councilMember(members.get(n))
                        .scoreLevel(yes ? "SCHOOL_APPROVE" : "SCHOOL_REJECT")
                        .build());
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @ParameterizedTest
    @CsvSource({
        "2,0,true,TRUONG_APPROVED",
        "1,1,true,PENDING_TRUONG_REVIEW",
        "0,2,false,TRUONG_REJECTED",
        "0,1,false,PENDING_TRUONG_REVIEW",
        "2,1,false,PENDING_TRUONG_REVIEW"
    })
    void finalizesOnlyWhenThresholdIsDecisive(
            int yes, int no, boolean approval, InnovationStatus expected) {
        for (int n = 0; n < yes + no; n++) ballot(n, n < yes);
        var result =
                service.vote(
                        "c",
                        "i",
                        new SchoolDecisionRequest(approval, approval ? null : "Thiếu minh chứng"));
        assertEquals(expected, idea.getStatus());
        assertEquals(5, result.eligibleCount());
        assertEquals(3, result.requiredYes());
        verify(audit).save(any());
        verify(votes).saveAndFlush(any());
    }

    @Test
    void authorInTheCouncilCountsInTheDenominator() { // 2026-12-12: tác giả vẫn là thành viên
        // hợp lệ
        idea.setUser(members.get(0).getUser());
        ballot(1, true);
        login(2);
        var result = service.vote("c", "i", new SchoolDecisionRequest(true, null));
        assertEquals(5, result.eligibleCount());
        assertEquals(2, result.yes());
        assertEquals(3, result.requiredYes());
        assertEquals(InnovationStatus.PENDING_TRUONG_REVIEW, idea.getStatus());
    }

    @Test
    void belowHalfOfFourStaysPending() {
        idea.setUser(members.get(0).getUser());
        login(2);
        var result = service.vote("c", "i", new SchoolDecisionRequest(true, null));
        assertEquals(1, result.yes());
        assertEquals(InnovationStatus.PENDING_TRUONG_REVIEW, idea.getStatus());
    }

    @Test
    void settleClosesCouncilAndDecidesPendingByCastVotes() { // hết thời gian biểu quyết: chốt
        // theo phiếu đã có
        idea.setUser(members.get(0).getUser());
        ballot(1, true);
        ballot(2, true);
        ballot(3, true);
        when(assignments.findByCouncil_Id("c"))
                .thenReturn(List.of(CouncilInnovation.builder().innovation(idea).build()));
        assertEquals(1, service.settle(council));
        assertEquals(InnovationStatus.TRUONG_APPROVED, idea.getStatus());
        assertEquals(CouncilStatus.COMPLETED, council.getStatus());
    }

    @Test
    void settleRejectsBelowHalf() {
        idea.setUser(members.get(0).getUser());
        ballot(1, true);
        ballot(2, false);
        when(assignments.findByCouncil_Id("c"))
                .thenReturn(List.of(CouncilInnovation.builder().innovation(idea).build()));
        service.settle(council);
        assertEquals(InnovationStatus.TRUONG_REJECTED, idea.getStatus());
        assertEquals(CouncilStatus.COMPLETED, council.getStatus());
    }

    @Test
    void authorAndLinkedCoauthorVotesCount() {
        idea.setUser(members.get(0).getUser());
        idea.getCoInnovation().add(CoInnovation.builder().user(members.get(1).getUser()).build());
        ballot(0, true);
        ballot(1, true);
        ballot(2, true);
        login(3);
        var result = service.vote("c", "i", new SchoolDecisionRequest(true, null));
        assertEquals(5, result.eligibleCount());
        assertEquals(4, result.yes());
        assertEquals(InnovationStatus.TRUONG_APPROVED, idea.getStatus());
    }

    @Test
    void authorMayVoteOnOwnInnovation() {
        idea.setUser(members.get(4).getUser());
        assertDoesNotThrow(() -> service.vote("c", "i", new SchoolDecisionRequest(true, null)));
        verify(votes).saveAndFlush(any());
    }

    @Test
    void duplicateAndBlankRejectionCannotWrite() {
        assertThrows(
                AppException.class,
                () -> service.vote("c", "i", new SchoolDecisionRequest(false, " ")));
        ballot(4, true);
        assertThrows(
                AppException.class,
                () -> service.vote("c", "i", new SchoolDecisionRequest(true, null)));
        verify(votes, never()).saveAndFlush(any());
        verifyNoInteractions(audit);
    }

    @Test
    void newSchoolCouncilScoresInsteadOfVoting() { // từ 2026-12-08: hội đồng Trường mới chấm
        // điểm như Khoa
        when(votes.hasVotes("c")).thenReturn(false);
        assertFalse(service.legacyVoting(council));
        assertThrows(
                AppException.class,
                () -> service.vote("c", "i", new SchoolDecisionRequest(true, null)));
        assertEquals(0, service.settle(council));
        verify(votes, never()).saveAndFlush(any());
    }

    @Test
    void rosterFreezesAfterAnyVote() {
        when(votes.hasVotes("c")).thenReturn(true);
        assertThrows(AppException.class, () -> service.requireEditableRoster(council));
    }
}
