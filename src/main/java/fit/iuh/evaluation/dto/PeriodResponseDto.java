package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.entity.enums.PeriodStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Date;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PeriodResponseDto {
    String id;
    String academicYear;
    String name;
    Date startDate;
    Date personalDeadline;
    Date unitDeadline;
    Date endDate;
    PeriodStatus status;
    String activeStage;
    Date createdAt;
}

