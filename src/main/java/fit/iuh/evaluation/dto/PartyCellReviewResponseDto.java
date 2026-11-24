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
    String politicalIdeology;
    String ethicsLifestyle;
    String disciplineAwareness;
    String workStyle;
    String dutyAssessment;
    String leadershipAssessment;
    String weaknesses;
    java.util.Map<String, Object> extraValues;
    String signatureUrl;
    Date reviewedAt;
}

