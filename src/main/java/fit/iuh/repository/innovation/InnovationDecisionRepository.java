package fit.iuh.repository.innovation;

import fit.iuh.entity.InnovationDecision;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface InnovationDecisionRepository extends JpaRepository<InnovationDecision, String> {
}
