package fit.iuh.evaluation.archive;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.Date;

/**
 * Một tài liệu của bộ hồ sơ đơn vị đã nộp (Mẫu 07, Mẫu 01/03/6 của từng người, mẫu bổ sung): dữ liệu đã chốt lúc Ký nộp và
 * đúng phiên bản mẫu lúc đó. File Word chỉ tạo khi có người mở lần đầu, rồi giữ lại ở {@code fileKey}.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "ees_dossier_snapshot",
        uniqueConstraints = @UniqueConstraint(name = "uq_ees_dossier_snapshot_key", columnNames = {"dossier_id", "archive_key"}))
public class DossierSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @Column(name = "dossier_id", nullable = false, length = 36)
    String dossierId;

    /** Mã tài liệu: MAU_07, MAU_0102:&lt;evaluationId&gt;, MAU_03:…, MAU_06:…, BS:&lt;templateId&gt;:&lt;ownerId&gt;. */
    @Column(name = "archive_key", nullable = false, length = 160)
    String archiveKey;

    @Column(name = "template_id", nullable = false)
    String templateId;

    @Column(name = "version_id", nullable = false)
    String versionId;

    /** Giá trị đã chốt (cả "Dữ liệu hệ thống"); ảnh chữ ký giữ dạng khoá "sig:…" của {@link fit.iuh.shared.signature.SignatureStore}. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "values_json", columnDefinition = "jsonb", nullable = false)
    String valuesJson;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "context_json", columnDefinition = "jsonb")
    String contextJson;

    @Column(name = "file_name", nullable = false)
    String fileName;

    /** File đã tạo (kho của đơn vị); null = chưa ai mở. */
    @Column(name = "file_key", length = 500)
    String fileKey;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    Date createdAt = new Date();
}
