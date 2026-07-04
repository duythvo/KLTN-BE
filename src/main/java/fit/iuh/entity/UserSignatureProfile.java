package fit.iuh.entity;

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
    String id;

    String pathUrl;
    String privateKey;
    String publicKey;
    String certificateSerial;
    String certificateIssuer;
    Date certificateValidFrom;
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
