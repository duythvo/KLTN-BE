package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PartyCellReviewRequestDto {

    @NotBlank(message = "evaluationId không được để trống")
    String evaluationId;

    @NotBlank(message = "Nhận xét về tư tưởng chính trị, đạo đức, lối sống không được để trống")
    String politicalMoralAssessment;

    String dutyAssessment;

    @NotBlank(message = "Nhận xét về năng lực lãnh đạo, quản lý không được để trống")
    String leadershipAssessment;

    String weaknesses;

    @NotNull(message = "Mức xếp loại chất lượng đề xuất không được để trống")
    AnnualEvaluationRating suggestedRating;

    String signatureUrl;
}

