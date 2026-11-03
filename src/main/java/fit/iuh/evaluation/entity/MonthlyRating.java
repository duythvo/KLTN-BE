package fit.iuh.evaluation.entity;

import fit.iuh.evaluation.engine.enums.MonthlyRatingGrade;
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
        name = "ees_monthly_ratings",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_monthly_rating_user_month_year", columnNames = {"user_id", "period_id", "month", "year"})
        },
        indexes = {
                @Index(name = "idx_monthly_rating_user_period", columnList = "user_id, period_id")
        }
)
@EntityListeners(AuditingEntityListener.class)
public class MonthlyRating {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @Column(name = "user_id", nullable = false)
    String userId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "period_id", nullable = false)
    EvaluationPeriod period;

    @Column(name = "month", nullable = false)
    Integer month; // 1 -> 12

    @Column(name = "year", nullable = false)
    Integer year;

    @Enumerated(EnumType.STRING)
    @Column(name = "rating", nullable = false, length = 20)
    MonthlyRatingGrade rating; // A, B, C, D

    @Column(name = "note")
    String note;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    Date updatedAt;

    @Column(name = "created_by")
    String createdBy;
}

