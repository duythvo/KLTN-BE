package fit.iuh.evaluation.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Date;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class EmulationDossierRequestDto {

    @NotBlank(message = "ID đợt đánh giá không được để trống")
    String periodId;

    @NotBlank(message = "ID đơn vị không được để trống")
    String departmentId;

    // Tờ trình 01
    String proposalNumber;
    Date proposalDate;
    String unitTitleProposed;

    // Biên bản 02
    String meetingMinutesNumber;
    Date meetingDate;
    Integer attendeeCount;
    Integer absentCount;

    // Danh sách đề xuất cá nhân & tập thể
    List<EmulationNominationDto> nominations;

    // Giải trình nếu vượt trần hoặc < 7 LĐTT
    Boolean hasExceptionExplanation;
    String exceptionExplanationText;
    String exceptionAttachmentUrl;

    // Bản scan chữ ký xác nhận
    String scannedProposalUrl;
    String scannedQualityMinutesUrl;
    String scannedMinutesUrl;
}

