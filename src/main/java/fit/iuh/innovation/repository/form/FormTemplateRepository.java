package fit.iuh.innovation.repository.form;

import fit.iuh.innovation.entity.FormTemplate;
import fit.iuh.innovation.entity.enums.TemplateStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FormTemplateRepository extends JpaRepository<FormTemplate, String> {

    /** Find all templates belonging to a specific innovation round */
    List<FormTemplate> findByInnovationRoundId(String roundId);

    /** Find templates by round and status (e.g. only ACTIVE templates) */
    List<FormTemplate> findByInnovationRoundIdAndStatus(String roundId, TemplateStatus status);

    /** Find a specific template within a round */
    Optional<FormTemplate> findByIdAndInnovationRoundId(String id, String roundId);

    /** Find all templates flagged for the system Template Library */
    List<FormTemplate> findByIsLibraryTemplateTrue();
}
