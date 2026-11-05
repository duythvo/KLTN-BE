package fit.iuh.evaluation.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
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
        name = "ees_rule_sets",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_ruleset_period_version", columnNames = {"period_id", "rule_version"})
        }
)
@EntityListeners(AuditingEntityListener.class)
public class RuleSet {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @Column(name = "rule_version", nullable = false)
    String ruleVersion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "period_id", nullable = false)
    EvaluationPeriod period;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "parameters_json", nullable = false, columnDefinition = "jsonb")
    String parametersJson;

    @Column(name = "description")
    String description;

    @Column(name = "is_active")
    @Builder.Default
    Boolean isActive = true;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    @Column(name = "created_by")
    String createdBy;
}

