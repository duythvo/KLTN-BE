package fit.iuh.innovation.repository.form;

import fit.iuh.innovation.entity.FormField;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FormFieldRepository extends JpaRepository<FormField, String> {

    /** Get all fields for a template, ordered by display order */
    List<FormField> findByFormTemplateIdOrderByOrderIndexAsc(String templateId);

    /** Find a specific field by template and key */
    Optional<FormField> findByFormTemplateIdAndFieldKey(String templateId, String fieldKey);

    /** Delete all fields belonging to a template (used when reconfiguring) */
    void deleteByFormTemplateId(String templateId);
}
