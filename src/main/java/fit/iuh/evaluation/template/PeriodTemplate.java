package fit.iuh.evaluation.template;

import fit.iuh.innovation.entity.TemplateVersion;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;

/** Mẫu V3 (đúng một phiên bản) mà một đợt dùng cho một chức năng (MAU_01, MAU_07_DON_VI…). */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "ees_period_templates")
public class PeriodTemplate {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @Column(name = "period_id", nullable = false, length = 36)
    String periodId;

    @Column(name = "form_code", nullable = false, length = 64)
    String formCode;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "template_version_id", nullable = false)
    TemplateVersion version;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    Instant createdAt = Instant.now();
}
