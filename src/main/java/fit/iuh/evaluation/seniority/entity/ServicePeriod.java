package fit.iuh.evaluation.seniority.entity;

import fit.iuh.evaluation.seniority.entity.enums.ServicePeriodType;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;
import java.util.Date;

@Entity
@Table(name = "ees_service_periods")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class ServicePeriod {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @Column(name = "user_id", nullable = false)
    String userId;

    @Column(name = "personal_id")
    String personalId;

    @Column(name = "organization_name", nullable = false)
    String organizationName;

    @Column(name = "department_name")
    String departmentName;

    @Column(name = "position_title")
    String positionTitle;

    @Column(name = "start_date", nullable = false)
    LocalDate startDate;

    @Column(name = "end_date")
    LocalDate endDate;

    @Enumerated(EnumType.STRING)
    @Column(name = "period_type", nullable = false)
    @Builder.Default
    ServicePeriodType periodType = ServicePeriodType.WORKING;

    @Column(name = "is_hazardous", nullable = false)
    @Builder.Default
    Boolean isHazardous = false;

    @Column(name = "notes", columnDefinition = "TEXT")
    String notes;

    @Column(name = "created_at")
    @Builder.Default
    Date createdAt = new Date();

    @Column(name = "updated_at")
    @Builder.Default
    Date updatedAt = new Date();
}

