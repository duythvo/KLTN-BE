package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Date;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PartyCellReviewResponseDto {
    String id;
    String evaluationId;
    String partyCellId;
    String reviewerId;
    String reviewerName;
    String politicalMoralAssessment;
    String dutyAssessment;
    String leadershipAssessment;
    String weaknesses;
    AnnualEvaluationRating suggestedRating;
    String signatureUrl;
    Date reviewedAt;
}

