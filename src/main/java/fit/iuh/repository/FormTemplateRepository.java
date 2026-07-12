package fit.iuh.repository;

import fit.iuh.entity.FormTemplate;
import fit.iuh.entity.InnovationRound;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FormTemplateRepository extends JpaRepository<FormTemplate, String> {
    List<FormTemplate> getFormTemplatesByInnovationRound(InnovationRound innovationRound);
}
