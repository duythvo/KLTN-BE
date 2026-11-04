package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Date;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class UnitEvaluationRequestDto {

    @NotBlank(message = "ID đợt đánh giá không được để trống")
    String periodId;

    @NotBlank(message = "ID đơn vị không được để trống")
    String departmentId;

    // Mẫu 06: Báo cáo công tác
    String workReportSummary;

    // Mẫu 07: Phiếu tự chấm điểm
    String criteriaScoresJson;
    Double totalSelfScore;

    @NotNull(message = "Mức tự xếp loại không được để trống")
    AnnualEvaluationRating proposedRating;

    // Mẫu 08: Biên bản họp đánh giá đơn vị
    String meetingMinutesSummary;
    Date meetingDate;
    Integer attendeeCount;
    Integer totalStaffCount;
    Double voteRatio;
}

