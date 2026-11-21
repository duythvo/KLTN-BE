package fit.iuh.evaluation.entity;

import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.entity.enums.UnitEvaluationStatus;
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
        name = "ees_unit_evaluations",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_ees_unit_eval_period_dept", columnNames = {"period_id", "department_id"})
        },
        indexes = {
                @Index(name = "idx_ees_unit_eval_period", columnList = "period_id"),
                @Index(name = "idx_ees_unit_eval_dept", columnList = "department_id"),
                @Index(name = "idx_ees_unit_eval_status", columnList = "status")
        }
)
@EntityListeners(AuditingEntityListener.class)
public class UnitEvaluation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "period_id", nullable = false)
    EvaluationPeriod period;

    @Column(name = "department_id", nullable = false, length = 36)
    String departmentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    @Builder.Default
    UnitEvaluationStatus status = UnitEvaluationStatus.DRAFT;

    // Mẫu 06: Báo cáo công tác
    @Column(name = "work_report_summary", columnDefinition = "TEXT")
    String workReportSummary;

    // Mẫu 07: Phiếu tự chấm điểm
    @Column(name = "criteria_scores_json", columnDefinition = "TEXT")
    String criteriaScoresJson;

    @Column(name = "total_self_score")
    @Builder.Default
    Double totalSelfScore = 0.0;

    @Enumerated(EnumType.STRING)
    @Column(name = "proposed_rating", nullable = false, length = 64)
    @Builder.Default
    AnnualEvaluationRating proposedRating = AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU;

    // Ma trận kỷ luật "Worst-case Wins"
    @Column(name = "max_discipline_severity", length = 32)
    String maxDisciplineSeverity;

    @Column(name = "is_rating_capped")
    @Builder.Default
    Boolean isRatingCapped = false;

    @Enumerated(EnumType.STRING)
    @Column(name = "rating_cap", length = 64)
    AnnualEvaluationRating ratingCap;

    @Column(name = "cap_reason", columnDefinition = "TEXT")
    String capReason;

    // Mẫu 08: Biên bản họp đánh giá đơn vị
    @Column(name = "meeting_minutes_summary", columnDefinition = "TEXT")
    String meetingMinutesSummary;

    @Temporal(TemporalType.DATE)
    @Column(name = "meeting_date")
    Date meetingDate;

    @Column(name = "attendee_count")
    @Builder.Default
    Integer attendeeCount = 0;

    @Column(name = "total_staff_count")
    @Builder.Default
    Integer totalStaffCount = 0;

    @Column(name = "vote_ratio")
    @Builder.Default
    Double voteRatio = 0.0;

    // Thẩm định cấp Trường
    @Column(name = "appraisal_score")
    Double appraisalScore;

    @Enumerated(EnumType.STRING)
    @Column(name = "appraisal_rating", length = 64)
    AnnualEvaluationRating appraisalRating;

    @Column(name = "appraisal_comment", columnDefinition = "TEXT")
    String appraisalComment;

    /** PHASE-15: Mẫu 07 cột "Ban Giám hiệu phụ trách đánh giá" + ghi chú từng tiêu chí (JSON). */
    @Column(name = "school_criteria_json", columnDefinition = "TEXT")
    String schoolCriteriaJson;

    // Khóa lạc quan chống race condition
    @Version
    @Column(name = "version", nullable = false)
    @Builder.Default
    Long version = 0L;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "submitted_at")
    Date submittedAt;

    @Column(name = "submitted_by", length = 36)
    String submittedBy;

    @CreatedDate
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "created_at", nullable = false, updatable = false)
    Date createdAt;

    @LastModifiedDate
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "updated_at", nullable = false)
    Date updatedAt;

    @Column(name = "created_by", length = 36)
    String createdBy;

    @Column(name = "updated_by", length = 36)
    String updatedBy;
}

