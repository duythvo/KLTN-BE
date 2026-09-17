package fit.iuh.repository;

import fit.iuh.entity.Innovation;
import fit.iuh.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InnovationRepository extends JpaRepository<Innovation, String> {
    Page<Innovation> findByUser(User currentUser, Pageable pageable);
    Innovation getInnovationById(String innovationId);
}
