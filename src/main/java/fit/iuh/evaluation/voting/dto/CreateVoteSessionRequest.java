package fit.iuh.evaluation.voting.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.*;

import java.math.BigDecimal;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateVoteSessionRequest {

    @NotBlank(message = "periodId không được để trống")
    private String periodId;

    @NotBlank(message = "Tiêu đề phiên bỏ phiếu không được để trống")
    private String title;

    private String academicYear;

    @Builder.Default
    private BigDecimal passingRatio = new BigDecimal("84.00");

    private Integer totalEligibleVoters;

    private String note;

    // Optional manual candidate IDs (if null, auto-imported from period's approved CSTĐCS nominations)
    private List<String> nominationIds;
}

