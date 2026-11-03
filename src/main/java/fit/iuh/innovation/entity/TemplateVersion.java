package fit.iuh.innovation.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.util.Date;

/**
 * Tracks an immutable snapshot of a {@link FormTemplate}'s .docx file in MinIO.
 * <p>
 * Every time a template's docx is re-uploaded after fields/documents have been
 * generated from it, a new TemplateVersion row is created (version number increments).
 * {@link TemplateField} records reference a TemplateVersion, not the FormTemplate
 * directly — so historical field mappings survive file updates.
 * <p>
 * The first upload creates version 1. Re-uploads create version 2, 3, ...
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "template_version")
@EntityListeners(AuditingEntityListener.class)
public class TemplateVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "template_version_id")
    String id;

    /** The parent template this version belongs to */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "form_template_id", nullable = false)
    FormTemplate formTemplate;

    /**
     * Monotonically increasing version counter within a template.
     * Version 1 = initial upload, 2 = first re-upload, etc.
     */
    @Column(name = "version_number", nullable = false)
    int versionNumber;

    /**
     * MinIO object key for the immutable .docx file of this version.
     * Example: "templates/roundId/templateId/template_v2.docx"
     */
    @Column(name = "file_key", nullable = false)
    String fileKey;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    @Column(name = "created_by")
    String createdBy;
}
