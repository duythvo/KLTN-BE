package fit.iuh.innovation.repository.form;

import fit.iuh.innovation.entity.FormData;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FormDataRepository extends JpaRepository<FormData, String> {
    List<FormData> findByInnovationId(String innovationId);
    List<FormData> findByFormTemplateId(String formTemplateId);
    void deleteByFormTemplateId(String formTemplateId);
}
