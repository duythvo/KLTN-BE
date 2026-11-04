package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.entity.enums.CouncilReviewStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class CouncilReviewRequestDto {

    @NotBlank(message = "Mã hồ sơ thi đua không được để trống")
    String dossierId;

    @NotNull(message = "Trạng thái thẩm định không được để trống")
    CouncilReviewStatus reviewStatus; // APPROVED, RETURNED, REJECTED, EXCEPTION_ACCEPTED

    String comments;

    Boolean isExceptionAccepted;

    String exceptionReason;
}

