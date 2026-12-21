package fit.iuh.innovation.entity;

import fit.iuh.innovation.entity.enums.CouncilStatus;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.shared.entity.Department;
import jakarta.persistence.*;
import java.util.Date;
import java.util.HashSet;
import java.util.Set;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Hội đồng thẩm định sáng kiến (cấp Khoa hoặc cấp Trường) trong một đợt: lịch làm việc, thành viên,
 * sáng kiến được phân công.
 */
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
            @Index(
                    name = "idx_council_round_dept",
                    columnList = "round_id, department_id, review_council_level"),
            @Index(name = "idx_council_code", columnList = "code")
        })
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

    /**
     * Mốc kết thúc (instant) — giữ để tương thích API/filter "active" cũ. Khi có endDate, finishAt
     * luôn được đồng bộ = cuối ngày endDate (UTC).
     */
    @Column(name = "finish_at")
    Date finishAt;

    /**
     * Ngày bắt đầu làm việc/chấm điểm (ngày lịch, lưu 00:00 UTC, bao gồm). Bất biến:
     * scoringPhase.startDate <= startDate <= endDate <= scoringPhase.endDate. NULL chỉ với hội đồng
     * cũ tạo trước khi có ràng buộc lịch.
     */
    @Column(name = "start_date")
    Date startDate;

    /** Ngày kết thúc làm việc/chấm điểm (ngày lịch, lưu 00:00 UTC, bao gồm). */
    @Column(name = "end_date")
    Date endDate;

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
