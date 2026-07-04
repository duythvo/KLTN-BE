package fit.iuh.repository;

import fit.iuh.entity.Innovation;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InnovationRepository extends JpaRepository<Innovation, String> {
}
