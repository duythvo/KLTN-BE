package fit.iuh.innovation.ai;

import org.springframework.data.jpa.repository.JpaRepository;

public interface DuplicateCheckRepository extends JpaRepository<DuplicateCheck, String> {
}
