package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.engine.dto.EligibilityResult;
import fit.iuh.evaluation.engine.dto.PersonalEvaluationSnapshot;
import fit.iuh.evaluation.engine.enums.AwardTitle;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PersonalEligibilitySummaryDto {
    String userId;
    String personalId;
    String fullName;
    String periodId;
    PersonalEvaluationSnapshot snapshot;
    EligibilityResult ldttResult;
    EligibilityResult cstdcsResult;
    AwardTitle highestEligibleTitle;
}

