package fit.iuh.evaluation.entity;

import fit.iuh.evaluation.entity.enums.EmulationDecisionStatus;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.util.Date;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "ees_emulation_decisions",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_ees_emul_decision_period", columnNames = {"period_id"})
        },
        indexes = {
                @Index(name = "idx_ees_decisions_period", columnList = "period_id"),
                @Index(name = "idx_ees_decisions_number", columnList = "decision_number")
        }
)
@EntityListeners(AuditingEntityListener.class)
public class EmulationDecision {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "period_id", nullable = false)
    EvaluationPeriod period;

    @Column(name = "decision_number", nullable = false, length = 100)
    String decisionNumber; // e.g. "1234/QĐ-ĐHCN"

    @Temporal(TemporalType.DATE)
    @Column(name = "sign_date", nullable = false)
    Date signDate;

    @Column(name = "signer_name", nullable = false)
    String signerName;

    @Column(name = "signer_title", length = 255)
    @Builder.Default
    String signerTitle = "Hiệu trưởng";

    @Column(name = "document_url", length = 512)
    String documentUrl;

    @Column(name = "summary", columnDefinition = "text")
    String summary;

    /** PHASE-15: người ký (CHU_TICH_HD_TRUONG) và chữ ký Profile lúc ký. */
    @Column(name = "signer_id", length = 36)
    String signerId;

    @jakarta.persistence.Convert(converter = fit.iuh.shared.signature.SignatureImageConverter.class) // DB giữ khoá file, entity vẫn là data URL
    @Column(name = "signature", columnDefinition = "text")
    String signature;

    @Column(name = "total_ldtt_count")
    @Builder.Default
    Integer totalLdttCount = 0;

    @Column(name = "total_cstdcs_count")
    @Builder.Default
    Integer totalCstdcsCount = 0;

    @Column(name = "total_collective_count")
    @Builder.Default
    Integer totalCollectiveCount = 0;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    @Builder.Default
    EmulationDecisionStatus status = EmulationDecisionStatus.ISSUED;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "issued_at")
    @Builder.Default
    Date issuedAt = new Date();

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    Date updatedAt;

    @Column(name = "created_by", length = 36)
    String createdBy;

    @Column(name = "updated_by", length = 36)
    String updatedBy;
}

