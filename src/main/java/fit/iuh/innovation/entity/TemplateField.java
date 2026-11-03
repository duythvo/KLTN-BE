package fit.iuh.innovation.entity;
import fit.iuh.innovation.entity.enums.TemplateFieldDataType;
import fit.iuh.shared.entity.User;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.util.Date;

/**
 * Stores the precise run-level position of a dynamic field inside a .docx template.
 * <p>
 * Unlike {@link FormField} (which holds user-facing metadata like label/type),
 * TemplateField knows exactly WHERE in the document the field lives — down to the
 * paragraph index, run index, and character offsets within that run.
 * <p>
 * <b>Position semantics:</b>
 * <ul>
 *   <li>For TEXT/NUMBER/DATE: {@code paragraphIndex} and {@code runIndex} address a
 *       body paragraph and run; {@code startOffset/endOffset} are char indices within
 *       that run's text. The selected characters are replaced at generation time.</li>
 *   <li>For TABLE: {@code tableIndex} addresses a table in the document body;
 *       {@code tableRowIndex} is the sample row to clone. {@code tableColumns} (jsonb)
 *       holds the column key→label mapping.</li>
 * </ul>
 * <p>
 * TemplateField belongs to a {@link TemplateVersion}, keeping historical field mappings
 * intact even after the template docx is re-uploaded.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "template_field",
       uniqueConstraints = @UniqueConstraint(
               name = "uq_template_field_key_version",
               columnNames = {"template_version_id", "field_key"}))
@EntityListeners(AuditingEntityListener.class)
public class TemplateField {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "template_field_id")
    String id;

    /** The template version this field belongs to */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_version_id", nullable = false)
    TemplateVersion templateVersion;

    /** Unique key for this field within the template (e.g. "candidateName") */
    @Column(name = "field_key", nullable = false)
    String fieldKey;

    /** Display label shown to the user in the data-entry form */
    @Column(name = "label", nullable = false)
    String label;

    /** Data type that governs generation behaviour */
    @Enumerated(EnumType.STRING)
    @Column(name = "data_type", nullable = false)
    TemplateFieldDataType dataType;

    // ── Body paragraph position (TEXT / NUMBER / DATE fields) ────────────────

    /** 0-based index of the XWPFParagraph in doc.getParagraphs(). -1 for TABLE fields. */
    @Column(name = "paragraph_index")
    @Builder.Default
    int paragraphIndex = -1;

    /** 0-based index of the XWPFRun within the paragraph. -1 for TABLE fields. */
    @Column(name = "run_index")
    @Builder.Default
    int runIndex = -1;

    /** Inclusive start character offset within the run's text. */
    @Column(name = "start_offset")
    int startOffset;

    /** Exclusive end character offset within the run's text. */
    @Column(name = "end_offset")
    int endOffset;

    // ── Table position (TABLE fields only) ───────────────────────────────────

    /**
     * 0-based index of the XWPFTable in doc.getTables(). Null for non-TABLE fields.
     * When set, paragraphIndex/runIndex/startOffset/endOffset are ignored.
     */
    @Column(name = "table_index")
    Integer tableIndex;

    /** 0-based index of the sample row to clone. Null for non-TABLE fields. */
    @Column(name = "table_row_index")
    Integer tableRowIndex;

    /**
     * JSON array of column definitions for TABLE fields.
     * Format: [{"key": "name", "label": "Họ và tên"}, ...]
     */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "table_columns", columnDefinition = "jsonb")
    String tableColumns;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;
}
