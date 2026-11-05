package fit.iuh.evaluation.voting.service;

import fit.iuh.evaluation.voting.dto.*;

import java.util.List;

public interface VotingService {

    VoteSessionResponseDto createSession(CreateVoteSessionRequest request, String actorId);

    List<VoteSessionResponseDto> getSessions(String periodId, String actorId);

    VoteSessionResponseDto getSessionDetail(String sessionId, String actorId);

    VoteSessionResponseDto openSession(String sessionId, String actorId);

    VoteSessionResponseDto closeSession(String sessionId, String actorId);

    VoteSessionResponseDto publishResults(String sessionId, String actorId);

    void submitBallot(String sessionId, SubmitBallotRequest request, String voterId);

    VoteSessionResponseDto simulateCouncilVotes(String sessionId, String actorId);

    VotingResultsSummaryDto getResultsSummary(String sessionId, String actorId);
}

