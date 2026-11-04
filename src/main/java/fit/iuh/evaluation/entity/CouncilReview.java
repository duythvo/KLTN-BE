package fit.iuh.evaluation.entity;

import fit.iuh.evaluation.entity.enums.CouncilReviewStatus;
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
        name = "ees_council_reviews",
        indexes = {
                @Index(name = "idx_ees_council_reviews_dossier", columnList = "dossier_id"),
                @Index(name = "idx_ees_council_reviews_period", columnList = "period_id"),
                @Index(name = "idx_ees_council_reviews_dept", columnList = "department_id"),
                @Index(name = "idx_ees_council_reviews_status", columnList = "review_status")
        }
)
@EntityListeners(AuditingEntityListener.class)
public class CouncilReview {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dossier_id", nullable = false)
    EmulationDossier dossier;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "period_id", nullable = false)
    EvaluationPeriod period;

    @Column(name = "department_id", nullable = false, length = 36)
    String departmentId;

    @Column(name = "reviewer_id", length = 36)
    String reviewerId;

    @Column(name = "reviewer_name")
    String reviewerName;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_status", nullable = false, length = 32)
    @Builder.Default
    CouncilReviewStatus reviewStatus = CouncilReviewStatus.PENDING;

    @Column(name = "comments", columnDefinition = "text")
    String comments;

    @Column(name = "is_exception_accepted", nullable = false)
    @Builder.Default
    Boolean isExceptionAccepted = false;

    @Column(name = "exception_reason", columnDefinition = "text")
    String exceptionReason;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "reviewed_at")
    Date reviewedAt;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    Date updatedAt;

    @Column(name = "created_by", length = 36)
    String createdBy;

    @Column(name = "updated_by", length = 36)
    String updatedBy;
}

