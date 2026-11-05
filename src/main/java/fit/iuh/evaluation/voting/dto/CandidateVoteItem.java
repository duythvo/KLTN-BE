package fit.iuh.evaluation.voting.dto;

import fit.iuh.evaluation.voting.entity.enums.VoteChoice;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CandidateVoteItem {

    @NotBlank(message = "candidateId không được để trống")
    private String candidateId;

    @NotNull(message = "voteChoice không được để trống")
    private VoteChoice voteChoice; // AGREE, DISAGREE, ABSTAIN
}

