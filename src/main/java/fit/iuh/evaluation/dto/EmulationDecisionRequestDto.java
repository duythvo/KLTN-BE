package fit.iuh.evaluation.dto;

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
public class EmulationDecisionRequestDto {

    @NotBlank(message = "Mã đợt đánh giá không được để trống")
    String periodId;

    @NotBlank(message = "Số quyết định không được để trống (ví dụ: 1234/QĐ-ĐHCN)")
    String decisionNumber;

    @NotNull(message = "Ngày ký quyết định không được để trống")
    Date signDate;

    @NotBlank(message = "Họ tên người ký không được để trống")
    String signerName;

    String signerTitle; // Default: Hiệu trưởng

    String documentUrl; // URL file scan PDF quyết định có dấu đỏ

    String summary; // Trích yếu nội dung quyết định
}

