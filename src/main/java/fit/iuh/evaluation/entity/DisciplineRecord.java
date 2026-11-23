package fit.iuh.evaluation.entity;

import fit.iuh.evaluation.engine.enums.DisciplineSeverity;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDate;
import java.util.Date;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "ees_discipline_records",
        indexes = {
                @Index(name = "idx_discipline_user", columnList = "user_id")
        }
)
@EntityListeners(AuditingEntityListener.class)
public class DisciplineRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @Column(name = "user_id", nullable = false)
    String userId;

    @Column(name = "department_id")
    String departmentId;

    @Column(name = "decision_number", nullable = false)
    String decisionNumber;

    @Enumerated(EnumType.STRING)
    @Column(name = "discipline_level", nullable = false)
    DisciplineSeverity disciplineLevel; // REPRIMAND, WARNING, DEMOTION, DISMISSAL

    @Column(name = "effective_from", nullable = false)
    LocalDate effectiveFrom;

    @Column(name = "effective_to")
    LocalDate effectiveTo;

    @Column(name = "reason", nullable = false, columnDefinition = "text")
    String reason;

    @Column(name = "issued_by")
    String issuedBy;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    @Column(name = "created_by")
    String createdBy;

    /** Nạp cùng file điểm tháng — ghi đè theo người + đợt mỗi lần ban hành điểm. */
    public static final String SOURCE_MONTHLY_IMPORT = "MONTHLY_IMPORT";

    /** MONTHLY_IMPORT hoặc null (nhập khác). */
    @Column(name = "source", length = 30)
    String source;

    @Column(name = "period_id")
    String periodId;
}
