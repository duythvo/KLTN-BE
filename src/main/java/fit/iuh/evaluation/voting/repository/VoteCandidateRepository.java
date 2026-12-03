package fit.iuh.evaluation.voting.repository;

import fit.iuh.evaluation.voting.entity.VoteCandidate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface VoteCandidateRepository extends JpaRepository<VoteCandidate, String> {

    List<VoteCandidate> findBySessionIdOrderByOrderIndexAsc(String sessionId);

    /** Các vòng bỏ phiếu một hồ sơ cá nhân đã tham gia (đơn vị + Hội đồng trường). */
    List<VoteCandidate> findByEvaluationId(String evaluationId);

    /** Hồ sơ đang là ứng viên của một vòng bình xét khoa đang mở (người bỏ phiếu được xem hồ sơ trong lúc bỏ phiếu). */
    @org.springframework.data.jpa.repository.Query("""
            select count(c) > 0 from VoteCandidate c where c.evaluationId = :evaluationId
            and c.session.departmentId = :departmentId
            and c.session.status = fit.iuh.evaluation.voting.entity.enums.VoteSessionStatus.OPENED
            and c.session.kind in (fit.iuh.evaluation.voting.entity.enums.VoteSessionKind.UNIT_RATING,
                fit.iuh.evaluation.voting.entity.enums.VoteSessionKind.UNIT_CSTDCS,
                fit.iuh.evaluation.voting.entity.enums.VoteSessionKind.UNIT_CSTDCS_TIE)""")
    boolean inOpenUnitRound(String evaluationId, String departmentId);
}

