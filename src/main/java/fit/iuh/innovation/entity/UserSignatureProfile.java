package fit.iuh.innovation.entity;
import fit.iuh.shared.entity.User;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.util.Date;
import java.util.Set;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "user_signature_profile")
@EntityListeners(AuditingEntityListener.class)
public class UserSignatureProfile {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "user_signature_profile_id")
    String id;

    @Column(name = "path_url")
    String pathUrl;
    @Column(name = "private_key")
    String privateKey;
    @Column(name = "public_key")
    String publicKey;
    @Column(name = "certificate_serial")
    String certificateSerial;
    @Column(name="certificate_issuer")
    String certificateIssuer;
    @Column(name = "certificate_valid_from")
    Date certificateValidFrom;
    @Column(name = "certificate_valid_to")
    Date certificateValidTo;

    @ManyToOne
    @JoinColumn(name = "user_id")
    User user;

    @OneToMany(mappedBy = "userSignatureProfile", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<DigitalSignature> digitalSignatures;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    Date updatedAt;
}
