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

    Optional<VoteSession> findFirstByPeriodIdAndDepartmentIdOrderByCreatedAtDesc(String periodId, String departmentId);

    Optional<VoteSession> findFirstByPeriodIdAndDepartmentIdAndKindOrderByCreatedAtDesc(String periodId, String departmentId, fit.iuh.evaluation.voting.entity.enums.VoteSessionKind kind);

    List<VoteSession> findByStatus(VoteSessionStatus status);
}

