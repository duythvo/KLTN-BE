package fit.iuh.innovation.entity;

import jakarta.persistence.*;
import java.util.Date;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Phân công một sáng kiến vào một hội đồng (mỗi sáng kiến chỉ thuộc một hội đồng mỗi cấp trong
 * đợt).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "council_innovations",
        uniqueConstraints = {
            @UniqueConstraint(
                    name = "uk_council_innovation",
                    columnNames = {"council_id", "innovation_id"})
        },
        indexes = {
            @Index(name = "idx_council_innovation", columnList = "council_id, innovation_id")
        })
@EntityListeners(AuditingEntityListener.class)
public class CouncilInnovation {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id")
    String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "council_id", nullable = false)
    Council council;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "innovation_id", nullable = false)
    Innovation innovation;

    @CreatedDate
    @Column(name = "assigned_at", updatable = false)
    Date assignedAt;

    @Column(name = "assigned_by")
    String assignedBy;
}
