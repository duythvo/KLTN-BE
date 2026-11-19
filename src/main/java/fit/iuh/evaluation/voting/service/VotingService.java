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

    /** Opens (or returns the running) unit vote of a faculty for a period; candidates are its staff declaring CSTĐCS. */
    VoteSessionResponseDto startUnitSession(String periodId, String departmentId, fit.iuh.evaluation.voting.entity.enums.VoteSessionKind kind, int durationMinutes, String actorId);

    VoteSessionResponseDto currentUnitSession(String periodId, String departmentId, fit.iuh.evaluation.voting.entity.enums.VoteSessionKind kind, String actorId);

    VoteSessionResponseDto extendUnitSession(String sessionId, int minutes, String actorId);

    fit.iuh.evaluation.entity.PersonalEvaluation rerate(String evaluationId, fit.iuh.evaluation.engine.enums.AnnualEvaluationRating rating, String note, String actorId);

    List<VoteSessionResponseDto> openForMe(String actorId);
}
