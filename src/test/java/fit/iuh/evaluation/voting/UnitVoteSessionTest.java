package fit.iuh.evaluation.voting;

import fit.iuh.evaluation.voting.dto.SubmitBallotRequest;
import fit.iuh.evaluation.voting.entity.VoteSession;
import fit.iuh.evaluation.voting.entity.enums.VoteSessionStatus;
import fit.iuh.evaluation.voting.repository.*;
import fit.iuh.evaluation.voting.service.impl.VotingServiceImpl;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.repository.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UnitVoteSessionTest {
    @Mock VoteSessionRepository sessions;
    @Mock fit.iuh.evaluation.policy.EvaluationAccessPolicy access;
    @Mock VoteCandidateRepository candidates;
    @Mock VoteParticipationRepository participations;
    @Mock BallotRepository ballots;
    @Mock UserRepository users;
    @InjectMocks VotingServiceImpl service;

    private VoteSession unitVote(Date expiresAt) {
        return VoteSession.builder().id("s1").periodId("p1").departmentId("d-cntt").status(VoteSessionStatus.OPENED)
                .expiresAt(expiresAt).totalEligibleVoters(3).totalParticipatedVoters(0).build();
    }

    @Test
    void staffOfAnotherUnitCannotVote() {
        when(sessions.findById("s1")).thenReturn(Optional.of(unitVote(new Date(System.currentTimeMillis() + 600_000))));
        when(users.findByPersonalId("gv-other")).thenReturn(Optional.of(User.builder().personalId("gv-other")
                .department(Department.builder().id("d-qtkd").build()).build()));
        assertThrows(AppException.class, () -> service.submitBallot("s1", new SubmitBallotRequest(List.of(), null), "gv-other"));
        verify(participations, never()).save(any());
    }

    @Test
    void expiredUnitVoteClosesAndRefusesBallots() {
        VoteSession expired = unitVote(new Date(System.currentTimeMillis() - 1_000));
        when(sessions.findById("s1")).thenReturn(Optional.of(expired));
        assertThrows(AppException.class, () -> service.submitBallot("s1", new SubmitBallotRequest(List.of(), null), "gv1"));
        assertEquals(VoteSessionStatus.CLOSED, expired.getStatus());
        verify(participations, never()).save(any());
    }
}
