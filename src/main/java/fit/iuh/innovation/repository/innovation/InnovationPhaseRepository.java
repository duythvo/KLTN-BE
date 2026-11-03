package fit.iuh.innovation.repository.innovation;

import fit.iuh.innovation.entity.InnovationPhase;
import fit.iuh.innovation.entity.InnovationRound;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface InnovationPhaseRepository extends JpaRepository<InnovationPhase, String> {
    @Query("""
    SELECT p FROM InnovationPhase p
    WHERE CURRENT_TIMESTAMP BETWEEN p.startDate AND p.endDate
        AND p.innovationRound.id = :innovationRoundId
""")
    InnovationPhase getInnovationPhaseCurrent(String innovationRoundId);

    List<InnovationPhase> findByInnovationRound_Id(String innovationRoundId);

    void deleteByInnovationRound_Id(String innovationRoundId);
}