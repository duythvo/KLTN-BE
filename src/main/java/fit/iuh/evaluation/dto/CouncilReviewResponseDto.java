package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.entity.enums.CouncilReviewStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Date;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class CouncilReviewResponseDto {
    String id;
    String dossierId;
    String periodId;
    String departmentId;
    String reviewerId;
    String reviewerName;
    CouncilReviewStatus reviewStatus;
    String comments;
    Boolean isExceptionAccepted;
    String exceptionReason;
    Date reviewedAt;
    Date createdAt;
}

