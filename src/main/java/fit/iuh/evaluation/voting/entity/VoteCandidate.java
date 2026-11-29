package fit.iuh.evaluation.voting.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;

@Entity
@Table(name = "ees_vote_candidates", indexes = {
        @Index(name = "idx_vote_candidates_session", columnList = "session_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VoteCandidate {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(length = 36)
    private String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id", nullable = false)
    private VoteSession session;

    @Column(name = "nomination_id", length = 36)
    private String nominationId;

    @Column(name = "nominee_id", nullable = false, length = 100)
    private String nomineeId;

    @Column(name = "nominee_name", nullable = false, length = 255)
    private String nomineeName;

    @Column(name = "department_id", length = 36)
    private String departmentId;

    @Column(name = "department_name", length = 255)
    private String departmentName;

    @Column(name = "award_title", nullable = false, length = 100)
    @Builder.Default
    private String awardTitle = "CHIEN_SI_THI_DUA_CO_SO";

    @Column(name = "agree_votes")
    @Builder.Default
    private Integer agreeVotes = 0;

    @Column(name = "disagree_votes")
    @Builder.Default
    private Integer disagreeVotes = 0;

    @Column(name = "abstain_votes")
    @Builder.Default
    private Integer abstainVotes = 0;

    @Column(name = "vote_ratio", precision = 5, scale = 2)
    @Builder.Default
    private BigDecimal voteRatio = BigDecimal.ZERO;

    @Column(name = "is_passed")
    @Builder.Default
    private Boolean isPassed = false;

    @Column(name = "order_index")
    @Builder.Default
    private Integer orderIndex = 0;

    /** The personal evaluation this candidate comes from (unit meeting rounds). */
    @Column(name = "evaluation_id", length = 36)
    private String evaluationId;

    /** Self rating being voted on in round 1. */
    @Column(name = "rating", length = 50)
    private String rating;

    /** Vòng bầu CSTĐCS: Trưởng khoa đề nghị vượt trần 15% (người > 50% phiếu nhưng ngoài suất). */
    @Column(name = "over_ceiling", nullable = false)
    @Builder.Default
    private Boolean overCeiling = false;

    /** Lý do đề nghị vượt trần (bắt buộc khi overCeiling). */
    @Column(name = "over_ceiling_reason", columnDefinition = "text")
    private String overCeilingReason;
}

