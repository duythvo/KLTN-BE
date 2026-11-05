package fit.iuh.evaluation.voting.repository;

import fit.iuh.evaluation.voting.entity.VoteParticipation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface VoteParticipationRepository extends JpaRepository<VoteParticipation, String> {

    boolean existsBySessionIdAndVoterId(String sessionId, String voterId);

    Optional<VoteParticipation> findBySessionIdAndVoterId(String sessionId, String voterId);

    long countBySessionId(String sessionId);

    void deleteBySessionId(String sessionId);

    List<VoteParticipation> findBySessionId(String sessionId);
}

