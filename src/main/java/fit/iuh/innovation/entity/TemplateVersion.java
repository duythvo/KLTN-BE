package fit.iuh.innovation.entity;

import jakarta.persistence.*;
import java.util.Date;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Bản chụp bất biến của file .docx của {@link FormTemplate} trong MinIO.
 *
 * <p>Mỗi lần lưu biểu mẫu tạo một dòng TemplateVersion mới (số phiên bản tăng dần). Phiên bản giữ
 * file Word và schema trường (fieldsV2Json) riêng, nên các văn bản tạo từ phiên bản cũ vẫn giữ bố
 * cục của chúng.
 *
 * <p>Lần tải đầu tạo phiên bản 1; các lần sau tạo phiên bản 2, 3, ...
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

    /** Biểu mẫu chứa phiên bản này. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "form_template_id", nullable = false)
    FormTemplate formTemplate;

    /** Số phiên bản tăng dần trong một biểu mẫu. 1 = lần tải đầu, 2 = lần tải lại đầu tiên, v.v. */
    @Column(name = "version_number", nullable = false)
    int versionNumber;

    /**
     * Khóa đối tượng MinIO của file .docx bất biến của phiên bản. Ví dụ:
     * "templates/roundId/templateId/template_v2.docx"
     */
    @Column(name = "file_key", nullable = false)
    String fileKey;

    /**
     * "v3" (content control trong Word). Dòng cũ có thể là v1 (null) hoặc v2: các engine đó đã gỡ.
     * Phiên bản không bao giờ thay đổi.
     */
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
    // Lưu JSON thô để cột JSONB này không phụ thuộc bộ map Jackson 2 của Hibernate.
    String fieldsV2Json;

    @Column(name = "archived")
    @Builder.Default
    Boolean archived = false;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    @Column(name = "created_by")
    String createdBy;
}
