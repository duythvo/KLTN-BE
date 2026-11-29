package fit.iuh.evaluation.template;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface FormSubmissionRepository extends JpaRepository<FormSubmission, String> {
    List<FormSubmission> findByPersonalEvaluationIdAndFormIdIn(String ownerId, Collection<String> formIds);

    List<FormSubmission> findByPersonalEvaluationIdInAndFormIdIn(Collection<String> ownerIds, Collection<String> formIds);

    List<FormSubmission> findByDossierIdAndFormIdIn(String ownerId, Collection<String> formIds);

    boolean existsByFormId(String formId);

    @Modifying
    @Query(value = """
            INSERT INTO ees_form_submissions (id, form_id, personal_evaluation_id, dossier_id, values_json, updated_by)
            VALUES (:id, :formId, :personalEvaluationId, :dossierId, CAST(:values AS jsonb), :actor)
            ON CONFLICT ON CONSTRAINT uk_ees_form_submission_owner
            DO UPDATE SET values_json = EXCLUDED.values_json, updated_by = EXCLUDED.updated_by,
                          updated_at = EXCLUDED.updated_at
            """, nativeQuery = true)
    void saveValues(String id, String formId, String personalEvaluationId, String dossierId, String values, String actor);
}
