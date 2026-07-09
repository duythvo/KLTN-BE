package fit.iuh.repository;

import fit.iuh.entity.ScoringCriteria;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ScoringCriteriaRepository extends JpaRepository<ScoringCriteria, String> {
}
