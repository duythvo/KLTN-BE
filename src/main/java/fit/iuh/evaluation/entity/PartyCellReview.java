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

    /** Bản ghép 4 mục con của mục 1.1 (giữ cho các trang cũ hiển thị). */
    @Column(name = "political_moral_assessment", nullable = false, columnDefinition = "text")
    String politicalMoralAssessment;

    // Mẫu 03 mục 1.1 — 4 mục con theo mẫu gốc
    @Column(name = "political_ideology", columnDefinition = "text")
    String politicalIdeology;

    @Column(name = "ethics_lifestyle", columnDefinition = "text")
    String ethicsLifestyle;

    @Column(name = "discipline_awareness", columnDefinition = "text")
    String disciplineAwareness;

    @Column(name = "work_style", columnDefinition = "text")
    String workStyle;


    @Column(name = "duty_assessment", columnDefinition = "text")
    String dutyAssessment;

    @Column(name = "leadership_assessment", columnDefinition = "text")
    String leadershipAssessment;

    @Column(name = "weaknesses", columnDefinition = "text")
    String weaknesses;

    /** Biến mới của mẫu Mẫu 03 (form sinh theo mẫu): tên biến → giá trị. */
    @Column(name = "extra_values_json", columnDefinition = "text")
    String extraValuesJson;

    @Enumerated(EnumType.STRING)
    /** Không còn dùng (Mẫu 03 gốc không có mục đề xuất xếp loại) — giữ cột cho dữ liệu cũ. */
    @Column(name = "suggested_rating", length = 50)
    AnnualEvaluationRating suggestedRating;

    @jakarta.persistence.Convert(converter = fit.iuh.shared.signature.SignatureImageConverter.class) // DB giữ khoá file, entity vẫn là data URL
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

