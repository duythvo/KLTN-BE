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
    Date ratingDeadline;
    Date personalDeadline;
    Date unitDeadline;

    /** Thẻ giai đoạn: key STAGE_1_INDIVIDUAL | STAGE_2_UNIT_MEETING | STAGE_3_SCHOOL_PUBLISH; tên, mô tả. */
    java.util.List<java.util.Map<String, String>> phases;
    Date endDate;
    PeriodStatus status;
    String activeStage;
    Date createdAt;

    /** Công văn hướng dẫn tổng kết thi đua của Trường (số, ngày). */
    String guidanceDocNumber;
    Date guidanceDocDate;
}

