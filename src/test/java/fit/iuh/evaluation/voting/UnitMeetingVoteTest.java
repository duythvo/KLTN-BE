package fit.iuh.evaluation.voting;

import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.evaluation.voting.entity.VoteCandidate;
import fit.iuh.evaluation.voting.entity.VoteSession;
import fit.iuh.evaluation.voting.entity.enums.VoteChoice;
import fit.iuh.evaluation.voting.entity.enums.VoteSessionKind;
import fit.iuh.evaluation.voting.entity.enums.VoteSessionStatus;
import fit.iuh.evaluation.voting.repository.*;
import fit.iuh.evaluation.voting.service.impl.VotingServiceImpl;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.*;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UnitMeetingVoteTest {
    @Mock VoteSessionRepository sessions;
    @Mock fit.iuh.evaluation.policy.EvaluationAccessPolicy access;
    @Mock VoteCandidateRepository candidates;
    @Mock VoteParticipationRepository participations;
    @Mock BallotRepository ballots;
    @Mock UserRepository users;
    @Mock PersonalEvaluationRepository evaluations;
    @Mock EvaluationPeriodRepository periods;
    @Mock DepartmentRepository departments;
    @InjectMocks VotingServiceImpl service;

    private VoteSession open(VoteSessionKind kind, int cast) {
        return VoteSession.builder().id("s1").periodId("p1").departmentId("d1").kind(kind).status(VoteSessionStatus.OPENED)
                .passingRatio(new java.math.BigDecimal("50.00")).totalEligibleVoters(10).totalParticipatedVoters(cast).build();
    }

    private static Object[] agree(String candidateId, long n) { return new Object[]{candidateId, VoteChoice.AGREE, n}; }

    private static PersonalEvaluation eval(String id, AnnualEvaluationRating unitRating, String titles) {
        return PersonalEvaluation.builder().id(id).userId("u-" + id).status(PersonalEvaluationStatus.UNIT_APPROVED)
                .selfRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU).unitRating(unitRating).registeredTitlesJson(titles).build();
    }

    @Test
    void round1NeedsMoreThanHalfOfBallotsCast() {
        VoteSession s = open(VoteSessionKind.UNIT_RATING, 4);
        VoteCandidate half = VoteCandidate.builder().id("c1").session(s).evaluationId("e1").build();
        VoteCandidate most = VoteCandidate.builder().id("c2").session(s).evaluationId("e2").build();
        PersonalEvaluation e1 = eval("e1", AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU, "[]");
        PersonalEvaluation e2 = eval("e2", null, "[]");
        when(sessions.findById("s1")).thenReturn(Optional.of(s));
        when(sessions.save(any())).thenAnswer(i -> i.getArgument(0));
        when(candidates.findBySessionIdOrderByOrderIndexAsc("s1")).thenReturn(List.of(half, most));
        when(ballots.countVotesGroupedByCandidateAndChoice("s1")).thenReturn(List.of(agree("c1", 2), agree("c2", 3)));
        when(evaluations.findById("e1")).thenReturn(Optional.of(e1));
        when(evaluations.findById("e2")).thenReturn(Optional.of(e2));

        service.closeSession("s1", "admin");

        assertFalse(half.getIsPassed());
        assertNull(e1.getUnitRating(), "2/4 = 50% is not more than half: waits for re-rating");
        assertTrue(most.getIsPassed());
        assertEquals(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU, e2.getUnitRating());
    }

    @Test
    void downgradeWithoutNoteIsRejected() {
        assertThrows(AppException.class, () -> service.rerate("e1", AnnualEvaluationRating.HOAN_THANH_NHIEM_VU, " ", "admin"));
        verifyNoInteractions(evaluations);
    }

    @Test
    void round2WaitsUntilEveryoneIsRated() {
        when(periods.findById("p1")).thenReturn(Optional.of(EvaluationPeriod.builder().id("p1").academicYear("2025-2026").build()));
        when(departments.findById("d1")).thenReturn(Optional.of(Department.builder().id("d1").departmentName("CNTT").build()));
        when(sessions.findFirstByPeriodIdAndDepartmentIdAndKindOrderByCreatedAtDesc("p1", "d1", VoteSessionKind.UNIT_CSTDCS)).thenReturn(Optional.empty());
        VoteSession round1 = VoteSession.builder().id("r1").status(VoteSessionStatus.CLOSED).kind(VoteSessionKind.UNIT_RATING).build();
        when(sessions.findFirstByPeriodIdAndDepartmentIdAndKindOrderByCreatedAtDesc("p1", "d1", VoteSessionKind.UNIT_RATING)).thenReturn(Optional.of(round1));
        when(users.findByDepartment_Id("d1")).thenReturn(List.of(User.builder().id("u-e1").personalId("gv1").build()));
        when(evaluations.findByPeriodIdAndUserIdIn(eq("p1"), any())).thenReturn(List.of(eval("e1", null, "[\"TITLE_CSTDCS\"]")));
        when(candidates.findBySessionIdOrderByOrderIndexAsc("r1")).thenReturn(List.of(VoteCandidate.builder().evaluationId("e1").build()));

        AppException ex = assertThrows(AppException.class,
                () -> service.openUnitRound("p1", "d1", VoteSessionKind.UNIT_CSTDCS, new java.util.Date(System.currentTimeMillis() + 86_400_000L), "admin"));
        assertTrue(ex.getMessage().contains("chưa được xếp loại lại"), ex.getMessage());
    }

    @Test
    void round2KeepsTopFifteenPercentOfLdttByAgreeVotes() {
        VoteSession s = open(VoteSessionKind.UNIT_CSTDCS, 6);
        VoteCandidate fewer = VoteCandidate.builder().id("c1").session(s).evaluationId("e0").build();
        VoteCandidate more = VoteCandidate.builder().id("c2").session(s).evaluationId("e1").build();
        when(sessions.findById("s1")).thenReturn(Optional.of(s));
        when(sessions.save(any())).thenAnswer(i -> i.getArgument(0));
        when(candidates.findBySessionIdOrderByOrderIndexAsc("s1")).thenReturn(List.of(fewer, more));
        when(ballots.countVotesGroupedByCandidateAndChoice("s1")).thenReturn(List.of(agree("c1", 3), agree("c2", 5)));
        // CV 882 tr.5: trần = 15% số cá nhân đạt LĐTT. 7 LĐTT (+ 3 người không đạt LĐTT + 1 tài khoản khóa) → floor(7 x 15%) = 1
        List<User> staff = new ArrayList<>(IntStream.range(0, 10).mapToObj(i -> User.builder().id("u-e" + i).build()).toList());
        staff.add(User.builder().id("u-off").disabled(true).build());
        when(users.findByDepartment_Id("d1")).thenReturn(staff);
        List<PersonalEvaluation> evals = new ArrayList<>();
        for (int i = 0; i < 7; i++) evals.add(eval("e" + i, AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU, "[\"TITLE_LDTT_CN\"]"));
        for (int i = 7; i < 10; i++) evals.add(eval("e" + i, AnnualEvaluationRating.HOAN_THANH_NHIEM_VU, "[\"TITLE_LDTT_CN\"]"));
        when(evaluations.findByPeriodIdAndUserIdIn(eq("p1"), any())).thenReturn(evals);

        service.closeSession("s1", "admin");

        assertTrue(more.getIsPassed());
        assertFalse(fewer.getIsPassed());
        assertTrue(s.getNote().contains("Chỉ tiêu CSTĐCS: 1"), s.getNote());
        assertTrue(s.getNote().contains("7 cá nhân đạt LĐTT"), s.getNote());
    }

    @Test
    void round2QuotaIsZeroBelowSevenLdtt() {
        VoteSession s = open(VoteSessionKind.UNIT_CSTDCS, 6);
        VoteCandidate only = VoteCandidate.builder().id("c1").session(s).evaluationId("e0").build();
        when(sessions.findById("s1")).thenReturn(Optional.of(s));
        when(sessions.save(any())).thenAnswer(i -> i.getArgument(0));
        when(candidates.findBySessionIdOrderByOrderIndexAsc("s1")).thenReturn(List.of(only));
        when(ballots.countVotesGroupedByCandidateAndChoice("s1")).thenReturn(List.<Object[]>of(agree("c1", 6)));
        // 20 thành viên nhưng chỉ 6 người đạt LĐTT → floor(6 x 15%) = 0 (trước đây tính theo 20 thành viên → 3)
        List<User> staff = IntStream.range(0, 20).mapToObj(i -> User.builder().id("u-e" + i).build()).toList();
        when(users.findByDepartment_Id("d1")).thenReturn(staff);
        List<PersonalEvaluation> evals = IntStream.range(0, 6)
                .mapToObj(i -> eval("e" + i, AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU, "[\"TITLE_LDTT_CN\"]")).toList();
        when(evaluations.findByPeriodIdAndUserIdIn(eq("p1"), any())).thenReturn(evals);

        service.closeSession("s1", "admin");

        assertFalse(only.getIsPassed());
        assertTrue(s.getNote().contains("Chỉ tiêu CSTĐCS: 0"), s.getNote());
    }
}
