package fit.iuh.innovation.entity;

import jakarta.persistence.*;
import java.util.Date;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Văn bản tạo từ FormTemplate với dữ liệu người dùng nhập. Lưu đường dẫn file .docx đã tạo và file
 * .pdf chuyển đổi.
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

    /** Đường dẫn file .docx đã tạo, tính từ thư mục gốc kho lưu trữ. */
    @Column(name = "docx_file_path")
    String docxFilePath;

    /** Đường dẫn file .pdf chuyển đổi, tính từ thư mục gốc kho lưu trữ. */
    @Column(name = "pdf_file_path")
    String pdfFilePath;

    /** Tên file đầu ra (vd. "don_de_nghi_nguyen_van_a.docx"). */
    @Column(name = "generated_file_name")
    String generatedFileName;

    /** Sáng kiến mà văn bản này được tạo cho. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "innovation_id")
    Innovation innovation;

    /** Biểu mẫu dùng để tạo văn bản này. */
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

    /** Id người đã tạo văn bản. */
    @Column(name = "generated_by")
    String generatedBy;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    Date updatedAt;
}
