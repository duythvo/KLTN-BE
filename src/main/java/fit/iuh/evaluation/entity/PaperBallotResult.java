package fit.iuh.evaluation.entity;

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
        name = "ees_paper_ballot_results",
        indexes = {
                @Index(name = "idx_ees_ballots_period", columnList = "period_id"),
                @Index(name = "idx_ees_ballots_nomination", columnList = "nomination_id"),
                @Index(name = "idx_ees_ballots_user", columnList = "user_id")
        }
)
@EntityListeners(AuditingEntityListener.class)
public class PaperBallotResult {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "period_id", nullable = false)
    EvaluationPeriod period;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "nomination_id")
    EmulationNomination nomination;

    @Column(name = "user_id", length = 36)
    String userId;

    @Column(name = "department_id", length = 36)
    String departmentId;

    @Column(name = "nominee_name", nullable = false)
    String nomineeName;

    @Column(name = "award_title", nullable = false, length = 64)
    String awardTitle;

    @Column(name = "total_votes", nullable = false)
    @Builder.Default
    Integer totalVotes = 0;

    @Column(name = "agree_votes", nullable = false)
    @Builder.Default
    Integer agreeVotes = 0;

    @Column(name = "disagree_votes", nullable = false)
    @Builder.Default
    Integer disagreeVotes = 0;

    @Column(name = "vote_ratio")
    @Builder.Default
    Double voteRatio = 0.0;

    @Column(name = "is_passed", nullable = false)
    @Builder.Default
    Boolean isPassed = true;

    @Column(name = "ballot_scan_url", length = 512)
    String ballotScanUrl;

    @Temporal(TemporalType.DATE)
    @Column(name = "meeting_date")
    Date meetingDate;

    @Column(name = "note", columnDefinition = "text")
    String note;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    Date updatedAt;

    @Column(name = "created_by", length = 36)
    String createdBy;
}

