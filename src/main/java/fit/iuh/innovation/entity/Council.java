package fit.iuh.innovation.entity;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.entity.enums.CouncilStatus;
import fit.iuh.shared.entity.Department;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.util.Date;
import java.util.HashSet;
import java.util.Set;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "councils",
        indexes = {
                @Index(name = "idx_council_round_dept", columnList = "round_id, department_id, review_council_level"),
                @Index(name = "idx_council_code", columnList = "code")
        }
)
@EntityListeners(AuditingEntityListener.class)
public class Council {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "council_id")
    String id;

    @Column(name = "code", unique = true, nullable = false)
    String code;

    @Column(name = "name", nullable = false)
    String name;

    @Column(name = "finish_at")
    Date finishAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_council_level", nullable = false)
    ReviewCouncilLevelEnum reviewCouncilLevelEnum;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    CouncilStatus status = CouncilStatus.NEW;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id")
    Department department;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "round_id")
    InnovationRound innovationRound;

    @OneToMany(mappedBy = "council", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    Set<CouncilMember> councilMembers = new HashSet<>();

    @OneToMany(mappedBy = "council", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    Set<CouncilInnovation> councilInnovations = new HashSet<>();

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    Date updatedAt;

    @Column(name = "created_by")
    @CreatedBy
    String createdBy;

    @Column(name = "updated_by")
    String updatedBy;

    @Version
    @Column(name = "version")
    Long version;
}
