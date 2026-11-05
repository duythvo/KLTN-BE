package fit.iuh.evaluation.voting.repository;

import fit.iuh.evaluation.voting.entity.Ballot;
import fit.iuh.evaluation.voting.entity.enums.VoteChoice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BallotRepository extends JpaRepository<Ballot, String> {

    long countBySessionId(String sessionId);

    long countByCandidateIdAndVoteChoice(String candidateId, VoteChoice voteChoice);

    void deleteBySessionId(String sessionId);

    @Query("SELECT b.candidateId, b.voteChoice, COUNT(b) FROM Ballot b WHERE b.sessionId = :sessionId GROUP BY b.candidateId, b.voteChoice")
    List<Object[]> countVotesGroupedByCandidateAndChoice(@Param("sessionId") String sessionId);
}

