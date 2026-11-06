package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.entity.enums.CvFormType;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Date;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PersonalCvDto {
    String id;
    String evaluationId;
    String userId;
    String academicYear;
    CvFormType cvType;
    String currentPosition;
    String currentAcademicRank;
    String currentDegree;
    String salaryGrade;
    String familyCircumstance;
    String healthStatus;
    String assetsAndIncome;
    String foreignRelations;
    Date updatedAt;
}

