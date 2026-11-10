package fit.iuh.innovation.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.util.Date;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * Tracks an immutable snapshot of a {@link FormTemplate}'s .docx file in MinIO.
 * <p>
 * Every time a template's docx is re-uploaded after fields/documents have been
 * generated from it, a new TemplateVersion row is created (version number increments).
 * A version holds its own Word files and field schema (fieldsV2Json), so the documents generated from an
 * older version keep their layout.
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

    /** "v3" (Word content controls). Older rows may hold v1 (null) or v2: those engines were removed. Versions are immutable. */
    @Column(name = "engine_version")
    @Builder.Default
    String engineVersion = "v3";

    @Column(name = "schema_version")
    Integer schemaVersion;

    @Column(name = "original_file_path")
    String originalFilePath;

    @Column(name = "compiled_file_path")
    String compiledFilePath;

    @Column(name = "original_sha256", length = 64)
    String originalSha256;

    @Column(name = "compiled_sha256", length = 64)
    String compiledSha256;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "fields_v2_json", columnDefinition = "jsonb")
    // Raw JSON avoids coupling this JSONB column to Hibernate's Jackson 2 mapper.
    String fieldsV2Json;

    @Column(name = "archived")
    @Builder.Default
    Boolean archived = false;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "migration_report_json", columnDefinition = "jsonb")
    String migrationReportJson;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    @Column(name = "created_by")
    String createdBy;
}
