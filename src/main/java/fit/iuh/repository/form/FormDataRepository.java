package fit.iuh.repository.form;

import fit.iuh.entity.FormData;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FormDataRepository extends JpaRepository<FormData, String> {
    List<FormData> findByInnovationId(String innovationId);
}
