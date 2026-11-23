package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.engine.enums.MonthlyRatingGrade;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class MonthlyRatingResponseDto {
    String id;
    String userId;
    String personalId;
    String fullName;
    String periodId;
    Integer month;
    Integer year;
    MonthlyRatingGrade rating;
    String note;
    /** Chỉ trong chi tiết lô: kỷ luật gắn với tháng này (REPRIMAND / WARNING / DEMOTION / DISMISSAL). */
    String disciplineLevel;
    String disciplineDecision;
}
