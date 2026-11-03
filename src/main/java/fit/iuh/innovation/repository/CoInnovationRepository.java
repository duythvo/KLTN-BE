package fit.iuh.innovation.repository;

import fit.iuh.innovation.entity.CoInnovation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CoInnovationRepository extends JpaRepository<CoInnovation, String> {
}
