package fit.iuh.evaluation.entity;

import fit.iuh.evaluation.entity.enums.PeriodStatus;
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
        name = "ees_evaluation_periods",
        indexes = {
                @Index(name = "idx_period_academic_year", columnList = "academic_year", unique = true)
        }
)
@EntityListeners(AuditingEntityListener.class)
public class EvaluationPeriod {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @Column(name = "academic_year", nullable = false, unique = true)
    String academicYear; // Ví dụ: "2026-2027"

    @Column(name = "name", nullable = false)
    String name;

    @Column(name = "start_date", nullable = false)
    Date startDate;

    /** Hạn thư ký nạp điểm tháng (trước ngày bắt đầu). */
    @Column(name = "rating_deadline")
    Date ratingDeadline;

    /** Công văn hướng dẫn của Trường (số, ngày) — in vào Tờ trình Mẫu 1. */
    @Column(name = "guidance_doc_number", length = 64)
    String guidanceDocNumber;

    @Column(name = "guidance_doc_date")
    Date guidanceDocDate;

    @Column(name = "personal_deadline", nullable = false)
    Date personalDeadline; // Mốc 10/7

    /** Hạn chi bộ nhận xét & trưởng đơn vị duyệt hồ sơ = chốt danh sách bình xét (null ở đợt cũ → dùng unitDeadline). */
    @Column(name = "review_deadline")
    Date reviewDeadline;

    @Column(name = "unit_deadline", nullable = false)
    Date unitDeadline; // Mốc 20/7 16h00

    @Column(name = "end_date")
    Date endDate; // không còn dùng (đợt kết thúc khi ban hành quyết định); chỉ công cụ test ghi vào

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    PeriodStatus status = PeriodStatus.OPEN;

    /** Tên / mô tả từng giai đoạn: [{"key":"STAGE_1_INDIVIDUAL","name":"…","description":"…"}, …]; null = tên mặc định. */
    @Column(name = "phases_json", columnDefinition = "text")
    String phasesJson;

    @Column(name = "active_stage")
    String activeStage; // STAGE_1_INDIVIDUAL, STAGE_2_PARTY_REVIEW, STAGE_3_UNIT_MEETING, STAGE_4_COUNCIL_APPRAISAL, STAGE_5_DECISION_ARCHIVE

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    Date updatedAt;

    @Column(name = "created_by")
    String createdBy;

    @Column(name = "updated_by")
    String updatedBy;
}

