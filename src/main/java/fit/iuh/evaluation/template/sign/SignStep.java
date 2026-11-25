package fit.iuh.evaluation.template.sign;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;

/** Một ô chữ ký của văn bản: ai ký, ở bước nào. WAITING → PENDING (tới lượt) → SIGNED. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "template_sign_steps")
public class SignStep {
    public enum Status { WAITING, PENDING, SIGNED }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "sign_step_id")
    String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "sign_request_id")
    SignRequest request;

    @Column(nullable = false)
    int step;

    @Column(name = "field_name", nullable = false, length = 128)
    String fieldName;

    @Column(name = "field_label", length = 2000)
    String fieldLabel;

    @Column(name = "signer_kind", nullable = false, length = 32)
    String signerKind;

    @Column(name = "signer_role", length = 64)
    String signerRole;

    @Column(name = "assignee_id", length = 36)
    String assigneeId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    Status status;

    @jakarta.persistence.Convert(converter = fit.iuh.shared.signature.SignatureImageConverter.class) // DB giữ khoá file, entity vẫn là data URL
    @Column(name = "signature_image", columnDefinition = "text")
    String signatureImage;

    @Column(name = "signer_name")
    String signerName;

    @Column(name = "signed_at")
    Instant signedAt;

    @Column(length = 64)
    String fingerprint;
}
