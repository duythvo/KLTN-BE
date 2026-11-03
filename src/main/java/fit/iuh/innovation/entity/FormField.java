package fit.iuh.innovation.entity;
import fit.iuh.innovation.entity.enums.FieldTypeEnum;
import fit.iuh.shared.entity.User;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.util.Date;
import java.util.HashSet;
import java.util.Set;

/**
 * Represents a single configurable field within a FormTemplate.
 * Each field corresponds to a placeholder found in the .docx template (e.g. {{ideaName}}, [Kính gửi]).
 * Admin configures the label, field type, and metadata after placeholder scanning.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "form_field")
@EntityListeners(AuditingEntityListener.class)
public class FormField {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "form_field_id")
    String id;

    /** Display label shown to the user (e.g. "Tên sáng kiến") */
    String label;

    /** The type of input control rendered on the frontend */
    @Enumerated(EnumType.STRING)
    @Column(name = "field_type")
    FieldTypeEnum fieldType;

    /** Whether this field must be filled before document generation */
    Boolean required;

    /** Display order in the form (lower = first) */
    @Column(name = "order_index")
    Integer orderIndex;

    /**
     * Unique key identifying this field within the template.
     * Derived from the placeholder text (e.g. "ideaName", "authors").
     * Used as the key in form data submission.
     */
    @Column(name = "field_key")
    String fieldKey;

    /**
     * The raw placeholder text as found in the .docx template.
     * Examples: "{{ideaName}}", "[Tên sáng kiến]"
     */
    @Column(name = "placeholder")
    String placeholder;

    /** Help text / description shown below the field */
    @Column(name = "description")
    String description;

    /** Default value pre-filled in the form (optional) */
    @Column(name = "default_value")
    String defaultValue;

    /**
     * JSON array of options for SELECT/DROPDOWN/RADIO field types.
     * Format: [{"value": "option1", "label": "Option 1"}, ...]
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "options", columnDefinition = "jsonb")
    String options;

    /**
     * JSON array of column definitions for TABLE field type.
     * Format: [{"key": "name", "label": "Họ và tên", "type": "TEXT"}, ...]
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "table_columns", columnDefinition = "jsonb")
    String tableColumns;

    @OneToMany(mappedBy = "formField", cascade = CascadeType.ALL)
    Set<FormData> formData = new HashSet<>();

    @ManyToOne
    @JoinColumn(name = "form_template_id")
    FormTemplate formTemplate;
}
