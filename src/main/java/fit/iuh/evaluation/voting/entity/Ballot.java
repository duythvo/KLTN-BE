package fit.iuh.evaluation.voting.entity;

import fit.iuh.evaluation.voting.entity.enums.VoteChoice;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "ees_ballots", indexes = {
        @Index(name = "idx_ballots_session", columnList = "session_id"),
        @Index(name = "idx_ballots_candidate", columnList = "candidate_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Ballot {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(length = 36)
    private String id;

    @Column(name = "session_id", nullable = false, length = 36)
    private String sessionId;

    @Column(name = "candidate_id", nullable = false, length = 36)
    private String candidateId;

    @Column(name = "nominee_id", nullable = false, length = 100)
    private String nomineeId;

    @Enumerated(EnumType.STRING)
    @Column(name = "vote_choice", nullable = false, length = 20)
    private VoteChoice voteChoice;

    // STRICTLY NO voterId and NO createdAt timestamp (ADR-010 Physical Anonymity)
}

