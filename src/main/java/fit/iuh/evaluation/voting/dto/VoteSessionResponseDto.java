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
public class VoteSessionResponseDto {

    private String id;
    private String periodId;
    private String title;
    private String academicYear;
    private VoteSessionStatus status;
    private Integer totalEligibleVoters;
    private Integer totalParticipatedVoters;
    private BigDecimal passingRatio;
    private String createdBy;
    private Date createdAt;
    private Date openedAt;
    private Date closedAt;
    private Date publishedAt;
    private String note;
    private String departmentId;
    private Date expiresAt;
    private fit.iuh.evaluation.voting.entity.enums.VoteSessionKind kind;
    /** Họp đơn vị: số người dự họp (mẫu số tỷ lệ biểu quyết). */
    private Integer attendeeCount;
    /** ELECTRONIC / PAPER. */
    private String mode;
    /** Chỉ người điều hành họp nhận được (để chiếu QR). */
    private String joinCode;

    // Current caller's participation state
    private boolean hasVoted;
    private Date votedAt;

    private List<VoteCandidateDto> candidates;
}

