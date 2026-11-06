package fit.iuh.evaluation.seniority.entity;

import fit.iuh.evaluation.seniority.entity.enums.AdvancedAwardType;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;
import java.util.Date;

@Entity
@Table(name = "ees_historical_awards")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class HistoricalAward {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @Column(name = "user_id", nullable = false)
    String userId;

    @Column(name = "personal_id")
    String personalId;

    @Column(name = "academic_year", nullable = false)
    String academicYear;

    @Enumerated(EnumType.STRING)
    @Column(name = "award_type", nullable = false)
    AdvancedAwardType awardType;

    @Column(name = "decision_number")
    String decisionNumber;

    @Column(name = "decision_date")
    LocalDate decisionDate;

    @Column(name = "awarded_by")
    String awardedBy;

    @Column(name = "has_initiative", nullable = false)
    @Builder.Default
    Boolean hasInitiative = false;

    @Column(name = "initiative_name")
    String initiativeName;

    @Column(name = "initiative_level")
    String initiativeLevel; // TRUONG, BO, TINH, TOAN_QUOC

    @Column(name = "notes", columnDefinition = "TEXT")
    String notes;

    @Column(name = "created_at")
    @Builder.Default
    Date createdAt = new Date();
}

