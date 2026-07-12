package fit.iuh.repository;

import fit.iuh.entity.FormTemplate;
import fit.iuh.entity.InnovationRound;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface InnovationRoundRepository extends JpaRepository<InnovationRound, String> {
    @Query("""
    SELECT r FROM InnovationRound r
    WHERE r.innovationRoundStatus = fit.iuh.entity.enums.InnovationRoundStatus.ACTIVE
    """)
    InnovationRound getInnovationRoundIsActive();
}