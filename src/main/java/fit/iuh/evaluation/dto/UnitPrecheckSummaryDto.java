package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class UnitPrecheckSummaryDto {

    String departmentId;
    String departmentName;
    String periodId;
    Integer totalStaff;
    Integer submittedStaffCount;
    Integer eligibleLdttCount;
    Integer cstdcsQuota;

    // Kỷ luật & Khống chế
    String maxDisciplineSeverity;
    Boolean isRatingCapped;
    AnnualEvaluationRating ratingCap;
    String capReason;

    // Điều kiện tập thể
    Boolean unitEligibleLdtt;
    Boolean unitEligibleLdxs;
    List<String> collectiveFailedReasons;
}

