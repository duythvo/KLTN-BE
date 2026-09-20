package fit.iuh.repository;

import fit.iuh.entity.CoInnovation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface CoInnovationRepository extends JpaRepository<CoInnovation, String> {
}
