package fit.iuh.evaluation.voting.entity;

import jakarta.persistence.*;
import lombok.*;

import java.util.Date;

@Entity
@Table(name = "ees_vote_participations", uniqueConstraints = {
        @UniqueConstraint(name = "uk_vote_session_voter", columnNames = {"session_id", "voter_id"})
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VoteParticipation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(length = 36)
    private String id;

    @Column(name = "session_id", nullable = false, length = 36)
    private String sessionId;

    @Column(name = "voter_id", nullable = false, length = 100)
    private String voterId;

    @Column(name = "voter_name", length = 255)
    private String voterName;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "voted_at", nullable = false, updatable = false)
    @Builder.Default
    private Date votedAt = new Date();
}

