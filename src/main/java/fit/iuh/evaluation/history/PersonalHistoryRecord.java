package fit.iuh.evaluation.history;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;

/**
 * One line of a staff member's own emulation history (entered by themselves): the rating, title or award
 * of a past academic year. Prefills the history tables of the personal dossier.
 */
@Entity
@Table(name = "ees_personal_history", indexes = @Index(name = "idx_personal_history_user", columnList = "user_id, kind, academic_year"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PersonalHistoryRecord {
    public enum Kind { RATING, TITLE, AWARD }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @Column(name = "user_id", nullable = false)
    String userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    Kind kind;

    @Column(name = "academic_year", nullable = false, length = 9)
    String academicYear;

    @Column(nullable = false, length = 500)
    String content;

    @Column(name = "decision_number", length = 200)
    String decisionNumber;

    @Column(name = "created_at", nullable = false)
    Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    Instant updatedAt;
}
