package fit.iuh.repository.innovation;

import fit.iuh.entity.InnovationPhase;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface InnovationPhaseRepository extends JpaRepository<InnovationPhase, String> {
}
