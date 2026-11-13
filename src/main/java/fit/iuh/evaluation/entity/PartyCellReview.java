package fit.iuh.evaluation.entity;

import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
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
        name = "ees_party_cell_reviews",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_party_review_evaluation", columnNames = {"evaluation_id"})
        }
)
@EntityListeners(AuditingEntityListener.class)
public class PartyCellReview {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "evaluation_id", nullable = false)
    PersonalEvaluation evaluation;

    @Column(name = "party_cell_id", nullable = false)
    String partyCellId;

    @Column(name = "reviewer_id", nullable = false)
    String reviewerId; // Bí thư hoặc Chi ủy viên

    @Column(name = "political_moral_assessment", nullable = false, columnDefinition = "text")
    String politicalMoralAssessment;

    @Column(name = "duty_assessment", columnDefinition = "text")
    String dutyAssessment;

    @Column(name = "leadership_assessment", columnDefinition = "text")
    String leadershipAssessment;

    @Column(name = "weaknesses", columnDefinition = "text")
    String weaknesses;

    @Enumerated(EnumType.STRING)
    @Column(name = "suggested_rating", nullable = false, length = 50)
    AnnualEvaluationRating suggestedRating;

    @Column(name = "signature_url", columnDefinition = "text")
    String signatureUrl;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "reviewed_at")
    @Builder.Default
    Date reviewedAt = new Date();

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;
}

