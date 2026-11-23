package fit.iuh.evaluation.voting.dto;

import jakarta.validation.constraints.NotEmpty;
import lombok.*;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SubmitBallotRequest {

    @NotEmpty(message = "Danh sách phiếu bầu không được để trống")
    private List<CandidateVoteItem> votes;

    /** Mã phòng bỏ phiếu (từ QR tại cuộc họp) — bắt buộc với vòng họp đơn vị điện tử. */
    private String joinCode;
}

