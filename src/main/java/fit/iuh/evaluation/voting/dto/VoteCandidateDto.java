package fit.iuh.evaluation.voting.dto;

import lombok.*;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class VoteCandidateDto {

    private String id;
    private String nominationId;
    private String nomineeId;
    private String nomineeName;
    private String departmentId;
    private String departmentName;
    private String awardTitle;

    // Recusal rules for current voter (ADR-010)
    private Boolean isRecused; // wrapper so JSON keeps the name "isRecused" the frontend reads
    private String recusalReason;

    // Tallied results (only populated once closed/published)
    private Integer agreeVotes;
    private Integer disagreeVotes;
    private Integer abstainVotes;
    private BigDecimal voteRatio;
    private Boolean isPassed;
    private Integer orderIndex;
    private String evaluationId;
    private String rating;
    /** Trưởng khoa đề nghị vượt trần 15% (vòng bầu CSTĐCS). */
    private Boolean overCeiling;
    private String overCeilingReason;
}

