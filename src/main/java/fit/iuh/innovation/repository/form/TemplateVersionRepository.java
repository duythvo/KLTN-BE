package fit.iuh.innovation.repository.form;

import fit.iuh.innovation.entity.TemplateVersion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TemplateVersionRepository extends JpaRepository<TemplateVersion, String> {

    /** All versions for a template, newest first */
    List<TemplateVersion> findByFormTemplateIdOrderByVersionNumberDesc(String templateId);

    /** The latest (highest version number) version for a template */
    Optional<TemplateVersion> findTopByFormTemplateIdOrderByVersionNumberDesc(String templateId);

    /** Check if any versions exist for a template */
    boolean existsByFormTemplateId(String templateId);

    /** How many versions exist for a template (used to compute next version number) */
    int countByFormTemplateId(String templateId);
}
