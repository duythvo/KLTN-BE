package fit.iuh.innovation.entity;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

/** Nhật ký thao tác quản trị / nghiệp vụ quan trọng (ai, làm gì, trên đối tượng nào, lúc nào). */
@Entity
@Getter
@Setter
@NoArgsConstructor
public class AdminAuditEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    private Instant createdAt = Instant.now();
    private String actor;
    private String action;
    private String target;

    public AdminAuditEvent(String actor, String action, String target) {
        this.actor = actor;
        this.action = action;
        this.target = target;
    }
}
