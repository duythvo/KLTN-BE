package fit.iuh.evaluation.template;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;

/** Giá trị một Mẫu bổ sung của một hồ sơ (cá nhân / chi bộ nhận xét / đơn vị). */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "ees_supplement_values")
public class SupplementValue {
    public enum OwnerType { PERSON, PARTY, UNIT }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @Column(name = "period_id", nullable = false, length = 36)
    String periodId;

    @Column(name = "template_id", nullable = false)
    String templateId;

    @Enumerated(EnumType.STRING)
    @Column(name = "owner_type", nullable = false, length = 16)
    OwnerType ownerType;

    @Column(name = "owner_id", nullable = false, length = 36)
    String ownerId;

    @Column(name = "values_json", columnDefinition = "text")
    String valuesJson;

    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    Instant updatedAt = Instant.now();

    @Column(name = "updated_by", length = 100)
    String updatedBy;
}
