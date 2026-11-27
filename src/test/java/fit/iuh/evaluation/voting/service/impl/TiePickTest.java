package fit.iuh.evaluation.voting.service.impl;

import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.entity.EmulationDossier;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.EmulationDossierStatus;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.policy.EvaluationAccessPolicy;
import fit.iuh.evaluation.repository.EmulationDossierRepository;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.evaluation.voting.entity.VoteCandidate;
import fit.iuh.evaluation.voting.entity.VoteSession;
import fit.iuh.evaluation.voting.entity.enums.VoteSessionKind;
import fit.iuh.evaluation.voting.entity.enums.VoteSessionStatus;
import fit.iuh.evaluation.voting.repository.*;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.repository.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

/** Không bật vòng 3, 2 người cùng 100% ở vòng 2, 1 suất: Trưởng khoa chọn 1 người. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TiePickTest {
    @Mock EvaluationAccessPolicy access;
    @Mock VoteSessionRepository sessions;
    @Mock VoteCandidateRepository candidates;
    @Mock VoteParticipationRepository participations;
    @Mock BallotRepository ballots;
    @Mock EvaluationPeriodRepository periods;
    @Mock EmulationDossierRepository dossiers;
    @Mock UserRepository users;
    @Mock PersonalEvaluationRepository evaluations;
    @InjectMocks VotingServiceImpl service;

    @Test
    void headPicksOneOfTwoTied() {
        Date past = new Date(System.currentTimeMillis() - 86_400_000L), future = new Date(System.currentTimeMillis() + 86_400_000L);
        EvaluationPeriod period = EvaluationPeriod.builder().id("p1").status(PeriodStatus.OPEN).reviewDeadline(past).unitDeadline(future).build();
        when(periods.findById("p1")).thenReturn(Optional.of(period));
        when(access.canOperateMeeting("p1", "d1")).thenReturn(true);
        EmulationDossier d = EmulationDossier.builder().id("dos").period(period).departmentId("d1").status(EmulationDossierStatus.DRAFT)
                .voteScheduleJson("{\"round1Start\":null,\"round3Enabled\":false}").build();
        when(dossiers.findByPeriodIdAndDepartmentId("p1", "d1")).thenReturn(Optional.of(d));

        VoteSession r1 = VoteSession.builder().id("r1").periodId("p1").departmentId("d1").kind(VoteSessionKind.UNIT_RATING).status(VoteSessionStatus.CLOSED).build();
        VoteSession r2 = VoteSession.builder().id("r2").periodId("p1").departmentId("d1").kind(VoteSessionKind.UNIT_CSTDCS).status(VoteSessionStatus.CLOSED).build();
        when(sessions.findFirstByPeriodIdAndDepartmentIdAndKindOrderByCreatedAtDesc("p1", "d1", VoteSessionKind.UNIT_RATING)).thenReturn(Optional.of(r1));
        when(sessions.findFirstByPeriodIdAndDepartmentIdAndKindOrderByCreatedAtDesc("p1", "d1", VoteSessionKind.UNIT_CSTDCS)).thenReturn(Optional.of(r2));
        when(sessions.findFirstByPeriodIdAndDepartmentIdAndKindOrderByCreatedAtDesc("p1", "d1", VoteSessionKind.UNIT_CSTDCS_TIE)).thenReturn(Optional.empty());
        when(sessions.save(any())).thenAnswer(i -> i.getArgument(0));
        when(candidates.findBySessionIdOrderByOrderIndexAsc("r1")).thenReturn(List.of());
        VoteCandidate a = VoteCandidate.builder().id("a").session(r2).evaluationId("e0").nominationId(null).nomineeId("gv1").nomineeName("A")
                .isPassed(null).voteRatio(new BigDecimal("100")).build();
        VoteCandidate b = VoteCandidate.builder().id("b").session(r2).evaluationId("e1").nomineeId("gv2").nomineeName("B")
                .isPassed(null).voteRatio(new BigDecimal("100")).build();
        when(candidates.findBySessionIdOrderByOrderIndexAsc("r2")).thenReturn(List.of(a, b));

        List<User> staff = IntStream.range(0, 7).mapToObj(i -> User.builder().id("u" + i).personalId("gv" + i).build()).toList();
        when(users.findByDepartment_Id("d1")).thenReturn(staff);
        when(evaluations.findByPeriodIdAndUserIdIn(eq("p1"), any())).thenReturn(IntStream.range(0, 7).mapToObj(i ->
                PersonalEvaluation.builder().id("e" + i).userId("u" + i).period(period).status(PersonalEvaluationStatus.UNIT_APPROVED)
                        .selfRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU).unitRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)
                        .registeredTitlesJson(i < 2 ? "[\"TITLE_LDTT_CN\",\"TITLE_CSTDCS\"]" : "[\"TITLE_LDTT_CN\"]").build()).toList());

        org.springframework.test.util.ReflectionTestUtils.setField(service, "eventPublisher", org.mockito.Mockito.mock(org.springframework.context.ApplicationEventPublisher.class));
        when(users.findByPersonalId("gv0")).thenReturn(Optional.of(staff.get(0)));
        service.pickTiedCstdcs("p1", "d1", List.of("e0"), "Thành tích nổi bật hơn", "gv0");

        assertTrue(a.getIsPassed());
        assertFalse(b.getIsPassed());
    }
}
