package fit.iuh.evaluation.voting.repository;

import fit.iuh.evaluation.voting.entity.VoteSession;
import fit.iuh.evaluation.voting.entity.enums.VoteSessionStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface VoteSessionRepository extends JpaRepository<VoteSession, String> {

    List<VoteSession> findByPeriodIdOrderByCreatedAtDesc(String periodId);

    Optional<VoteSession> findByPeriodIdAndStatus(String periodId, VoteSessionStatus status);

    List<VoteSession> findAllByOrderByCreatedAtDesc();
}

