package fit.iuh.innovation.entity;

import fit.iuh.innovation.entity.enums.TemplateStatus;
import jakarta.persistence.*;
import java.util.Date;
import java.util.HashSet;
import java.util.Set;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Biểu mẫu văn bản (.docx) gắn với một đợt sáng kiến (hoặc thuộc thư viện). Mỗi lần lưu tạo một
 * {@link TemplateVersion} chứa file Word và schema trường; người dùng điền dữ liệu theo các trường
 * đó để tạo văn bản.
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

    /** Mô tả / ghi chú về biểu mẫu (tùy chọn). */
    String description;

    /**
     * Đường dẫn file .docx của biểu mẫu, tính từ thư mục gốc của kho lưu trữ. Ví dụ:
     * "templates/{roundId}/{templateId}/template.docx"
     */
    @Column(name = "template_file_path")
    String templateFilePath;

    /** Tên file gốc khi tải lên (vd. "don_de_nghi.docx"). */
    @Column(name = "original_file_name")
    String originalFileName;

    /** Trạng thái vòng đời của biểu mẫu. */
    @Enumerated(EnumType.STRING)
    @Column(name = "status")
    @Builder.Default
    TemplateStatus status = TemplateStatus.DRAFT;

    /** Mã loại biểu mẫu chuẩn (vd. MAU_1, MAU_2, ..., MAU_7). */
    @Column(name = "template_type")
    String templateType;

    /**
     * Target audience (e.g. Đơn vị / Khoa / Viện, Viên chức / Người lao động, Phòng QLKH & HTQT)
     */
    @Column(name = "target_audience")
    String targetAudience;

    /** Biểu mẫu có thuộc Thư viện biểu mẫu của hệ thống không. */
    @Column(name = "is_library_template")
    @Builder.Default
    Boolean isLibraryTemplate = false;

    @Builder.Default
    @OneToMany(mappedBy = "formTemplate", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<TemplateVersion> versions = new HashSet<>();

    @Builder.Default
    @OneToMany(mappedBy = "formTemplate", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<GeneratedDocument> generatedDocuments = new HashSet<>();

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
