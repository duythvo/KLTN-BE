package fit.iuh.innovation.repository.form;

import fit.iuh.innovation.entity.FormTemplate;
import fit.iuh.innovation.entity.enums.TemplateStatus;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface FormTemplateRepository extends JpaRepository<FormTemplate, String> {

    @org.springframework.data.jpa.repository.Lock(
            jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select t from FormTemplate t where t.id = :id")
    Optional<FormTemplate> findForMarkerUpdate(
            @org.springframework.data.repository.query.Param("id") String id);

    /** Find all templates belonging to a specific innovation round */
    List<FormTemplate> findByInnovationRoundId(String roundId);

    /** Find templates by round and status (e.g. only ACTIVE templates) */
    List<FormTemplate> findByInnovationRoundIdAndStatus(String roundId, TemplateStatus status);

    /** Find a specific template within a round */
    Optional<FormTemplate> findByIdAndInnovationRoundId(String id, String roundId);

    /** Find all templates flagged for the system Template Library */
    List<FormTemplate> findByIsLibraryTemplateTrue();
}
