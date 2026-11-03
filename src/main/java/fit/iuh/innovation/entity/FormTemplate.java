package fit.iuh.innovation.entity;
import fit.iuh.innovation.entity.enums.TemplateStatus;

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
 * Represents a document template (e.g. .docx) attached to an InnovationRound.
 * Admin uploads a .docx file, system scans for placeholders, and fields are configured.
 * Users then fill in form data based on these fields to generate documents.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "form_template")
@EntityListeners(AuditingEntityListener.class)
public class FormTemplate {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "formt_template_id")
    String id;

    /** Display name of this template (e.g. "Đơn đề nghị công nhận sáng kiến") */
    String name;

    /** Optional description/notes about this template */
    String description;

    /**
     * Path to the uploaded .docx template file, relative to the storage base directory.
     * Example: "templates/{roundId}/{templateId}/template.docx"
     */
    @Column(name = "template_file_path")
    String templateFilePath;

    /** Original filename as uploaded by the admin (e.g. "don_de_nghi.docx") */
    @Column(name = "original_file_name")
    String originalFileName;

    /** Lifecycle status of this template */
    @Enumerated(EnumType.STRING)
    @Column(name = "status")
    @Builder.Default
    TemplateStatus status = TemplateStatus.DRAFT;

    /** Standard template type code (e.g. MAU_1, MAU_2, ..., MAU_7) */
    @Column(name = "template_type")
    String templateType;

    /** Target audience (e.g. Đơn vị / Khoa / Viện, Viên chức / Người lao động, Phòng QLKH & HTQT) */
    @Column(name = "target_audience")
    String targetAudience;

    /** Whether this template is saved to the system-wide Template Library */
    @Column(name = "is_library_template")
    @Builder.Default
    Boolean isLibraryTemplate = false;

    @Builder.Default
    @OneToMany(mappedBy = "formTemplate", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<FormField> fields = new HashSet<>();

    @Builder.Default
    @OneToMany(mappedBy = "formTemplate", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<TemplateVersion> versions = new HashSet<>();

    @Builder.Default
    @OneToMany(mappedBy = "formTemplate", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<GeneratedDocument> generatedDocuments = new HashSet<>();

    @Builder.Default
    @OneToMany(mappedBy = "formTemplate", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<FormData> formDataList = new HashSet<>();

    @ManyToOne
    @JoinColumn(name = "innovation_round_id")
    InnovationRound innovationRound;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    Date updatedAt;

    @Column(name = "created_by")
    String createdBy;

    @Column(name = "updated_by")
    String updatedBy;
}
