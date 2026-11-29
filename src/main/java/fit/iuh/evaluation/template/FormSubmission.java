package fit.iuh.evaluation.template;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;

@Entity
@Table(name = "ees_form_submissions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FormSubmission {
    public enum OwnerType { PERSON, UNIT }

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "form_id", nullable = false, length = 36)
    private String formId;

    @Column(name = "personal_evaluation_id", length = 36)
    private String personalEvaluationId;

    @Column(name = "dossier_id", length = 36)
    private String dossierId;

    @Column(name = "unit_evaluation_id", length = 36)
    private String unitEvaluationId;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "values_json", nullable = false, columnDefinition = "jsonb")
    private String valuesJson;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by", length = 100)
    private String updatedBy;
}
