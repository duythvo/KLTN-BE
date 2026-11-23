package fit.iuh.evaluation.entity;

import fit.iuh.evaluation.engine.enums.MonthlyRatingGrade;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

/** Một điểm tháng trong lô nạp (chưa có hiệu lực cho đến khi lô được ban hành). */
@Entity
@Table(name = "ees_monthly_rating_batch_items",
        uniqueConstraints = @UniqueConstraint(name = "uk_mr_item_user_month", columnNames = {"batch_id", "user_id", "month", "year"}))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class MonthlyRatingBatchItem {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "batch_id", nullable = false)
    MonthlyRatingBatch batch;

    @Column(name = "user_id", nullable = false)
    String userId;

    @Column(nullable = false)
    Integer month;

    @Column(nullable = false)
    Integer year;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    MonthlyRatingGrade rating;

    @Column(columnDefinition = "TEXT")
    String note;

    /** Kỷ luật có hiệu lực trong tháng này (nạp cùng file điểm, PHASE-16); null = không. */
    @Enumerated(EnumType.STRING)
    @Column(name = "discipline_level", length = 20)
    fit.iuh.evaluation.engine.enums.DisciplineSeverity disciplineLevel;

    @Column(name = "discipline_decision", length = 100)
    String disciplineDecision;
}
