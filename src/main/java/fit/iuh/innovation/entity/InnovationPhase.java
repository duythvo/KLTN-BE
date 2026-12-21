package fit.iuh.innovation.entity;

import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import jakarta.persistence.*;
import java.util.Date;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/** Một giai đoạn của đợt (Nộp, Chấm cấp Khoa, Chấm cấp Trường, Công bố). */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "innovation-phase")
@EntityListeners(AuditingEntityListener.class)
public class InnovationPhase {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "innovation_phase_id")
    String id;

    String name;

    @Column(name = "start_date")
    Date startDate;

    @Column(name = "end_date")
    Date endDate;

    @Enumerated(EnumType.STRING)
    ReviewCouncilLevelEnum reviewCouncilLevel;

    @Enumerated(EnumType.STRING)
    PhaseTypeEnum phaseType;

    @Column(name = "description", columnDefinition = "TEXT")
    String description;

    @Column(name = "phase_order")
    Integer phaseOrder;

    @Column(name = "is_deadline")
    boolean isDeadline;

    @Column(name = "created_at")
    Date createdAt;

    @Column(name = "updated_at")
    Date updatedAt;

    @Column(name = "Created_by")
    String createdBy;

    @Column(name = "updated_by")
    String updatedBy;

    @Column(name = "allow_late_submission")
    boolean allowLateSubmission;

    /**
     * Nộp trễ được đến hết ngày này (chỉ khi allowLateSubmission); null với đợt cũ = không có
     * khoảng trễ.
     */
    @Column(name = "late_submission_until")
    Date lateSubmissionUntil;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @ManyToOne
    @JoinColumn(name = "innovation_round_id")
    @org.hibernate.annotations.OnDelete(action = org.hibernate.annotations.OnDeleteAction.CASCADE)
    InnovationRound innovationRound;
}
