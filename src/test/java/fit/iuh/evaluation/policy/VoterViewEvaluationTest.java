package fit.iuh.evaluation.policy;

import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.voting.repository.VoteCandidateRepository;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.repository.user.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Bình xét online: giảng viên cùng khoa xem hồ sơ của ứng viên chỉ khi vòng còn mở. */
class VoterViewEvaluationTest {
    final VoteCandidateRepository candidates = mock(VoteCandidateRepository.class);
    final EvaluationAccessPolicy policy = new EvaluationAccessPolicy(mock(UserRepository.class));
    final User voter = user("u1", "cntt"), nominee = user("u2", "cntt"), other = user("u3", "qtkd");
    final PersonalEvaluation ev = PersonalEvaluation.builder().id("e2").build();

    VoterViewEvaluationTest() {
        policy.setVoteCandidates(candidates);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("gv", null, AuthorityUtils.createAuthorityList("ROLE_GIANG_VIEN")));
    }

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    static User user(String id, String dept) {
        return User.builder().id(id).department(Department.builder().id(dept).build()).build();
    }

    @Test void openRoundOfSameDepartmentAllowsViewing() {
        when(candidates.inOpenUnitRound("e2", "cntt")).thenReturn(true);
        assertTrue(policy.canViewEvaluation(voter, ev, nominee));
    }

    @Test void closedRoundBlocksViewing() {
        when(candidates.inOpenUnitRound("e2", "cntt")).thenReturn(false);
        assertFalse(policy.canViewEvaluation(voter, ev, nominee));
    }

    @Test void otherDepartmentIsBlockedEvenWhileRoundIsOpen() {
        when(candidates.inOpenUnitRound(anyString(), anyString())).thenReturn(true);
        assertFalse(policy.canViewEvaluation(other, ev, nominee));
    }
}
