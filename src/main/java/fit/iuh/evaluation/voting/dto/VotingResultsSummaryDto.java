package fit.iuh.evaluation.voting.dto;

import fit.iuh.evaluation.voting.entity.enums.VoteSessionStatus;
import lombok.*;

import java.math.BigDecimal;
import java.util.Date;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VotingResultsSummaryDto {

    private String sessionId;
    private String periodId;
    private String sessionTitle;
    private String academicYear;
    private VoteSessionStatus status;
    private Integer totalEligibleVoters;
    private Integer totalParticipatedVoters;
    private BigDecimal voterParticipationRate;
    private BigDecimal passingRatioThreshold;
    private Date closedAt;

    private int totalCandidates;
    private int passedCandidatesCount;
    private int failedCandidatesCount;

    private List<VoteCandidateDto> passedCandidates;
    private List<VoteCandidateDto> failedCandidates;
}

