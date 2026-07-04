package fit.iuh.repository;

import fit.iuh.entity.FormData;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FormDataRepository extends JpaRepository<FormData, String> {
}
