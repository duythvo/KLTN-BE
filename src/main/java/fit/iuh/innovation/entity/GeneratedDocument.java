package fit.iuh.innovation.entity;
import fit.iuh.shared.entity.User;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.util.Date;

/**
 * Tracks a document generated from a FormTemplate with user-submitted data.
 * Stores paths to both the generated .docx and converted .pdf files.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "generated_documents")
@EntityListeners(AuditingEntityListener.class)
public class GeneratedDocument {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "generated_document_id")
    String id;

    /** Path to the generated .docx file, relative to storage base */
    @Column(name = "docx_file_path")
    String docxFilePath;

    /** Path to the converted .pdf file, relative to storage base */
    @Column(name = "pdf_file_path")
    String pdfFilePath;

    /** Generated output filename (e.g. "don_de_nghi_nguyen_van_a.docx") */
    @Column(name = "generated_file_name")
    String generatedFileName;

    /** Original template filename for reference */
    @Column(name = "original_template_name")
    String originalTemplateName;

    /** File size in bytes (of the .docx) */
    @Column(name = "file_size")
    Long fileSize;

    /** The innovation this document was generated for */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "innovation_id")
    Innovation innovation;

    /** The template used to generate this document */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "form_template_id")
    FormTemplate formTemplate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_version_id")
    TemplateVersion templateVersion;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "input_values_json", columnDefinition = "jsonb")
    String inputValuesJson;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "source_context_json", columnDefinition = "jsonb")
    String sourceContextJson;

    /** ID of the user who generated this document */
    @Column(name = "generated_by")
    String generatedBy;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    Date updatedAt;
}
