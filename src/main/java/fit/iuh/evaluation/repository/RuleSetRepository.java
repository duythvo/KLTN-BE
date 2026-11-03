package fit.iuh.evaluation.repository;

import fit.iuh.evaluation.entity.RuleSet;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface RuleSetRepository extends JpaRepository<RuleSet, String> {
    Optional<RuleSet> findByPeriodIdAndIsActiveTrue(String periodId);
    Optional<RuleSet> findByPeriodIdAndRuleVersion(String periodId, String ruleVersion);
}

