package fit.iuh.evaluation.entity;

import fit.iuh.evaluation.entity.enums.NominationType;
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
        name = "ees_emulation_nominations",
        indexes = {
                @Index(name = "idx_ees_nominations_dossier", columnList = "dossier_id"),
                @Index(name = "idx_ees_nominations_user", columnList = "user_id"),
                @Index(name = "idx_ees_nominations_title", columnList = "award_title")
        }
)
@EntityListeners(AuditingEntityListener.class)
public class EmulationNomination {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dossier_id", nullable = false)
    EmulationDossier dossier;

    @Column(name = "user_id", length = 36)
    String userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "nomination_type", nullable = false, length = 32)
    @Builder.Default
    NominationType nominationType = NominationType.INDIVIDUAL;

    @Column(name = "award_title", nullable = false, length = 64)
    String awardTitle;

    @Column(name = "is_recommended", nullable = false)
    @Builder.Default
    Boolean isRecommended = true;

    // Kết quả biểu quyết tại cuộc họp đơn vị
    @Column(name = "vote_count")
    @Builder.Default
    Integer voteCount = 0;

    @Column(name = "vote_total")
    @Builder.Default
    Integer voteTotal = 0;

    @Column(name = "vote_percentage")
    @Builder.Default
    Double votePercentage = 0.0;

    @Column(name = "note", columnDefinition = "TEXT")
    String note;

    @CreatedDate
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "created_at", nullable = false, updatable = false)
    Date createdAt;

    @LastModifiedDate
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "updated_at", nullable = false)
    Date updatedAt;
}

