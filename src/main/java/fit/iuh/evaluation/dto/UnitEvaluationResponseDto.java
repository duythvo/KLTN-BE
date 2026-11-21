package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.entity.enums.UnitEvaluationStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Date;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class UnitEvaluationResponseDto {

    String id;
    String periodId;
    String academicYear;
    String periodName;
    String departmentId;
    String departmentName;
    UnitEvaluationStatus status;

    // Mẫu 06
    String workReportSummary;

    // Mẫu 07
    String criteriaScoresJson;
    Double totalSelfScore;
    AnnualEvaluationRating proposedRating;

    // Kỷ luật & Khống chế trần
    String maxDisciplineSeverity;
    Boolean isRatingCapped;
    AnnualEvaluationRating ratingCap;
    String capReason;

    // Mẫu 08
    String meetingMinutesSummary;
    Date meetingDate;
    Integer attendeeCount;
    Integer totalStaffCount;
    Double voteRatio;

    // Thẩm định
    Double appraisalScore;
    AnnualEvaluationRating appraisalRating;
    String appraisalComment;
    String schoolCriteriaJson;

    Long version;
    Date submittedAt;
    String submittedBy;
    Date createdAt;
    Date updatedAt;
}

