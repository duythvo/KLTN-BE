package fit.iuh.evaluation.voting.service.impl;

import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.evaluation.voting.entity.VoteCandidate;
import fit.iuh.evaluation.voting.entity.VoteSession;
import fit.iuh.evaluation.voting.entity.enums.VoteSessionKind;
import fit.iuh.evaluation.voting.entity.enums.VoteSessionStatus;
import fit.iuh.evaluation.voting.repository.VoteCandidateRepository;
import fit.iuh.evaluation.voting.repository.VoteSessionRepository;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/** Vòng 3 (bầu lại khi bằng tỷ lệ ở suất cuối): vẫn bằng / không ai bỏ phiếu → giữ "bằng tỷ lệ" để Trưởng khoa chọn. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TieRoundSettleTest {
    @Mock VoteSessionRepository sessions;
    @Mock VoteCandidateRepository candidates;
    @Mock UserRepository users;
    @Mock PersonalEvaluationRepository evaluations;
    @InjectMocks VotingServiceImpl service;

    private VoteCandidate cand(String id, VoteSession s, String eval, Boolean passed, String ratio) {
        return VoteCandidate.builder().id(id).session(s).evaluationId(eval).nomineeName(eval).isPassed(passed).voteRatio(new BigDecimal(ratio)).build();
    }

    private void sevenLdtt() { // 7 LĐTT → 1 suất CSTĐCS
        List<User> staff = new ArrayList<>(IntStream.range(0, 7).mapToObj(i -> User.builder().id("u" + i).build()).toList());
        when(users.findByDepartment_Id("d1")).thenReturn(staff);
        when(evaluations.findByPeriodIdAndUserIdIn(eq("p1"), any())).thenReturn(IntStream.range(0, 7).mapToObj(i ->
                PersonalEvaluation.builder().id("e" + i).userId("u" + i).status(PersonalEvaluationStatus.UNIT_APPROVED)
                        .unitRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU).registeredTitlesJson("[\"TITLE_LDTT_CN\"]").build()).toList());
    }

    private List<VoteCandidate> settle(String ratioA, String ratioB) {
        VoteSession r2 = VoteSession.builder().id("r2").periodId("p1").departmentId("d1").kind(VoteSessionKind.UNIT_CSTDCS)
                .status(VoteSessionStatus.CLOSED).build();
        List<VoteCandidate> r2c = List.of(cand("a2", r2, "eA", null, "75"), cand("b2", r2, "eB", null, "75"));
        VoteSession tie = VoteSession.builder().id("t").periodId("p1").departmentId("d1").kind(VoteSessionKind.UNIT_CSTDCS_TIE)
                .status(VoteSessionStatus.CLOSED).build();
        // vòng 3: 4 người bỏ phiếu, mỗi người 2/4 = 50% → dưới ngưỡng "quá nửa" của vòng thường
        List<VoteCandidate> tc = List.of(cand("a3", tie, "eA", false, ratioA), cand("b3", tie, "eB", false, ratioB));
        when(sessions.findFirstByPeriodIdAndDepartmentIdAndKindOrderByCreatedAtDesc("p1", "d1", VoteSessionKind.UNIT_CSTDCS)).thenReturn(Optional.of(r2));
        when(candidates.findBySessionIdOrderByOrderIndexAsc("r2")).thenReturn(r2c);
        sevenLdtt();
        service.settleUnitRound(tie, tc);
        return r2c;
    }

    @Test
    void stillTiedAfterRound3LeavesThePickToTheHead() {
        List<VoteCandidate> r2 = settle("50", "50");
        assertNull(r2.get(0).getIsPassed(), "vẫn bằng tỷ lệ → Trưởng khoa chọn");
        assertNull(r2.get(1).getIsPassed());
    }

    @Test
    void round3RanksTiedPeopleEvenBelowHalf() {
        List<VoteCandidate> r2 = settle("50", "25");
        assertTrue(r2.get(0).getIsPassed(), "cao hơn ở vòng bầu lại thì lấy suất, không cần quá nửa");
        assertFalse(r2.get(1).getIsPassed());
    }
}
