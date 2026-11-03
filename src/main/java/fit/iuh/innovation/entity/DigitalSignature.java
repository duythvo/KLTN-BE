package fit.iuh.innovation.entity;
import fit.iuh.innovation.entity.enums.SignatureStatusEnum;
import fit.iuh.innovation.entity.enums.DocumentType;
import fit.iuh.shared.entity.User;

import fit.iuh.shared.entity.enums.UserRole;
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
@Table(name = "digital_signature")
@EntityListeners(AuditingEntityListener.class)
public class DigitalSignature {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "digital_signature_id")
    String id;

    @Column(name = "document_type")
    DocumentType documentType;

    @Column(name = "signed_as_role")
    UserRole singedAsRole;

    @Column(name = "sign_at")
    Date signAt;

    @Column(name = "signature_hash")
    String signatureHash;

    @Column(name = "document_hash")
    String documentHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "signature_status")
    SignatureStatusEnum signatureStatus;

    @ManyToOne
    @JoinColumn(name = "user_id")
    User user;

    @ManyToOne
    @JoinColumn(name = "innovation_id")
    Innovation innovation;

    @ManyToOne
    @JoinColumn(name = "user_signature_profile_id")
    UserSignatureProfile userSignatureProfile;

    @ManyToOne
    @JoinColumn(name = "report_id")
    Report report;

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
