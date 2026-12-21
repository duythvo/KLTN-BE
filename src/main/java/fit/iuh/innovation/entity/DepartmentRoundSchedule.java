package fit.iuh.innovation.entity;

import fit.iuh.shared.entity.Department;
import jakarta.persistence.*;
import java.time.LocalDate;
import java.util.Date;
import lombok.*;
import lombok.experimental.FieldDefaults;

/**
 * Lịch con cấp khoa trong một đợt: Nộp ở khoa → Chấm điểm ở khoa (ngày lịch, gồm cả hai đầu). Hai
 * khoảng được phép chồng nhau khi khoa gia hạn nộp trễ trong lúc đang chấm (bài trễ tự vào hội đồng
 * khoa đang mở).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "department_round_schedule",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "uq_department_round_schedule",
                        columnNames = {"innovation_round_id", "department_id"}))
public class DepartmentRoundSchedule {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "innovation_round_id", nullable = false)
    InnovationRound innovationRound;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "department_id", nullable = false)
    Department department;

    @Column(name = "submission_start", nullable = false)
    LocalDate submissionStart;

    @Column(name = "submission_end", nullable = false)
    LocalDate submissionEnd;

    @Column(name = "scoring_start", nullable = false)
    LocalDate scoringStart;

    @Column(name = "scoring_end", nullable = false)
    LocalDate scoringEnd;

    @Column(name = "updated_by")
    String updatedBy;

    @Column(name = "updated_at")
    Date updatedAt;

    public String departmentId() {
        return department == null ? null : department.getId();
    }

    public boolean submissionOpen(LocalDate today) {
        return !today.isBefore(submissionStart) && !today.isAfter(submissionEnd);
    }

    public boolean scoringOpen(LocalDate today) {
        return !today.isBefore(scoringStart) && !today.isAfter(scoringEnd);
    }
}
