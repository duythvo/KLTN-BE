package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.entity.enums.EvaluationFormType;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Date;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PersonalEvaluationResponseDto {
    String id;
    String periodId;
    String academicYear;
    String periodName;
    String userId;
    String personalId;
    String fullName;
    String departmentName;
    EvaluationFormType formType;
    PersonalEvaluationStatus status;
    AnnualEvaluationRating selfRating;
    List<String> registeredTitles;
    String strengths;
    String weaknesses;
    String remedies;
    String criteriaScoresJson;

    Boolean isProxy;
    String proxyUserId;
    String proxyUserName;
    String proxySignatureScanUrl;

    Boolean isManager;
    Boolean isPartyMember;
    String partyCellId;
    String returnReason;
    AnnualEvaluationRating unitRating;
    String unitRatingNote;

    String signatureUrl;
    Date signedAt;
    String cstdcsReportJson;

    Date submittedAt;
    Date createdAt;
    Date updatedAt;

    PartyCellReviewResponseDto partyCellReview;

    // Điều kiện bình xét thi đua & Kỷ luật (Phục vụ UI/UX & Data Integrity)
    Integer workingMonths;
    /** Months of the period that already have a monthly rating (12 are required to declare). */
    Integer ratedMonths;
    Boolean isUnderSixMonths;
    Boolean hasActiveDiscipline;
    String activeDisciplineReason;
    Boolean isEligibleForEmulation;
    String emulationIneligibleReason;
    Long countMonthsA;
    Long countMonthsB;
    Long countMonthsC;
    Long countMonthsD;
}

