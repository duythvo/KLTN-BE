package fit.iuh.repository;

import fit.iuh.entity.Council;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CouncilRepository extends JpaRepository<Council, String> {
}
