package fit.iuh.evaluation.repository;

import fit.iuh.evaluation.entity.EmulationDecision;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface EmulationDecisionRepository extends JpaRepository<EmulationDecision, String> {
    Optional<EmulationDecision> findByPeriodId(String periodId);
    Optional<EmulationDecision> findByDecisionNumber(String decisionNumber);
    boolean existsByPeriodId(String periodId);
}

