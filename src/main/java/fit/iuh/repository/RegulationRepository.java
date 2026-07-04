package fit.iuh.repository;

import fit.iuh.entity.Regulation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RegulationRepository extends JpaRepository<Regulation, String> {
}
