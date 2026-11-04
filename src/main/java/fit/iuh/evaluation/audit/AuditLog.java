package fit.iuh.evaluation.audit;
// AuditLog Entity

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.util.Date;

@Entity
@Table(name = "ees_audit_logs", indexes = {
        @Index(name = "idx_audit_actor", columnList = "actor_id, created_at"),
        @Index(name = "idx_audit_target", columnList = "target_entity_type, target_entity_id"),
        @Index(name = "idx_audit_action", columnList = "action_type, created_at")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", length = 36)
    private String id;

    @Column(name = "actor_id", nullable = false, length = 100)
    private String actorId;

    @Column(name = "actor_role", length = 100)
    private String actorRole;

    @Column(name = "action_type", nullable = false, length = 100)
    private String actionType; // VIEW_PII, SUBMIT, APPROVE, REJECT, RECALCULATE, LOGIN

    @Column(name = "target_entity_type", nullable = false, length = 100)
    private String targetEntityType;

    @Column(name = "target_entity_id", nullable = false, length = 100)
    private String targetEntityId;

    @Column(name = "ip_address", length = 50)
    private String ipAddress;

    @Column(name = "user_agent", length = 500)
    private String userAgent;

    @Column(name = "status", nullable = false, length = 50)
    @Builder.Default
    private String status = "SUCCESS";

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "details_json", columnDefinition = "jsonb")
    private String detailsJson; // JSON metadata, tuyệt đối không chứa PII dạng rõ

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Date createdAt = new Date();
}

