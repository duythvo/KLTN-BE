package fit.iuh.evaluation.voting.entity;

import fit.iuh.evaluation.voting.entity.enums.VoteSessionStatus;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

@Entity
@Table(name = "ees_vote_sessions", indexes = {
        @Index(name = "idx_vote_session_period", columnList = "period_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VoteSession {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(length = 36)
    private String id;

    @Column(name = "period_id", nullable = false, length = 36)
    private String periodId;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(name = "academic_year", length = 20)
    private String academicYear;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    @Builder.Default
    private VoteSessionStatus status = VoteSessionStatus.CREATED;

    @Column(name = "total_eligible_voters")
    @Builder.Default
    private Integer totalEligibleVoters = 0;

    @Column(name = "total_participated_voters")
    @Builder.Default
    private Integer totalParticipatedVoters = 0;

    @Column(name = "passing_ratio", precision = 5, scale = 2)
    @Builder.Default
    private BigDecimal passingRatio = new BigDecimal("84.00");

    @Column(name = "created_by", length = 100)
    private String createdBy;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Date createdAt = new Date();

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "opened_at")
    private Date openedAt;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "closed_at")
    private Date closedAt;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "published_at")
    private Date publishedAt;

    @Column(columnDefinition = "TEXT")
    private String note;

    /** Set for a unit (faculty) vote; null for the school council vote. */
    @Column(name = "department_id", length = 36)
    private String departmentId;

    /** Unit votes close by themselves at this time. */
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "expires_at")
    private Date expiresAt;

    /** Round of a unit meeting; null for the school council vote. */
    @Enumerated(EnumType.STRING)
    @Column(name = "kind", length = 30)
    private fit.iuh.evaluation.voting.entity.enums.VoteSessionKind kind;

    /** Họp đơn vị: số người dự họp — mẫu số của tỷ lệ biểu quyết (PHASE-10 S2-D2). */
    @Column(name = "attendee_count")
    private Integer attendeeCount;

    /** Họp đơn vị: ELECTRONIC (bỏ phiếu trên hệ thống) hoặc PAPER (nhập tay kết quả phiếu giấy, S2-D3); null = điện tử. */
    @Column(name = "mode", length = 20)
    private String mode;

    /** Mã phòng bỏ phiếu của vòng điện tử (QR / link chiếu tại cuộc họp); bỏ phiếu phải kèm mã này. */
    @Column(name = "join_code", length = 16)
    private String joinCode;

    @OneToMany(mappedBy = "session", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    @OrderBy("orderIndex ASC")
    private List<VoteCandidate> candidates = new ArrayList<>();
}

