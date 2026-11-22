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
}

