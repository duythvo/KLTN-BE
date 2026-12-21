package fit.iuh.innovation.entity;

import jakarta.persistence.*;
import java.util.Date;
import lombok.*;
import lombok.experimental.FieldDefaults;

/**
 * Một lần ký vào ô chữ ký của văn bản đã tạo (vd. trưởng đơn vị ký "Xác nhận của đơn vị" ở Mẫu 2) —
 * cũng là lịch sử ký.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "document_signature")
public class DocumentSignature {
    public enum Method {
        PROFILE,
        DRAWN
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "generated_document_id", nullable = false)
    GeneratedDocument document;

    @Column(name = "innovation_id", nullable = false)
    String innovationId;

    @Column(name = "field_name", nullable = false)
    String fieldName;

    @Column(name = "signer_user_id")
    String signerUserId;

    @Column(name = "signer_name")
    String signerName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    Method method;

    @Column(name = "signed_at", nullable = false)
    Date signedAt;
}
