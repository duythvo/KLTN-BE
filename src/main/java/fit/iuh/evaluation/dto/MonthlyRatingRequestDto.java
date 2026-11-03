package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.engine.enums.MonthlyRatingGrade;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class MonthlyRatingRequestDto {
    @NotBlank(message = "userId is required")
    String userId;

    @NotBlank(message = "periodId is required")
    String periodId;

    @NotNull(message = "month is required")
    @Min(1)
    @Max(12)
    Integer month;

    @NotNull(message = "year is required")
    Integer year;

    @NotNull(message = "rating is required")
    MonthlyRatingGrade rating;

    String note;
}

