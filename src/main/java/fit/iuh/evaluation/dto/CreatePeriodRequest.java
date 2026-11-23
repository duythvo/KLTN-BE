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
public class CreatePeriodRequest {
    @NotBlank(message = "Năm học không được để trống (ví dụ: 2026-2027)")
    String academicYear;

    @NotBlank(message = "Tên đợt đánh giá không được để trống")
    String name;

    @NotNull(message = "Ngày bắt đầu không được để trống")
    Date startDate;

    @NotNull(message = "Hạn nạp điểm tháng không được để trống")
    Date ratingDeadline;

    @NotNull(message = "Hạn chót cá nhân (Mẫu 02) không được để trống")
    Date personalDeadline;

    @NotNull(message = "Hạn duyệt hồ sơ (chi bộ nhận xét & đơn vị duyệt) không được để trống")
    Date reviewDeadline;

    @NotNull(message = "Hạn chót cấp đơn vị (Mẫu 07) không được để trống")
    Date unitDeadline;

    @NotNull(message = "Ngày kết thúc không được để trống")
    Date endDate;

    /** Công văn hướng dẫn tổng kết thi đua của Trường (số, ngày). */
    @NotBlank(message = "Số công văn hướng dẫn của Trường không được để trống")
    String guidanceDocNumber;
    @NotNull(message = "Ngày công văn hướng dẫn không được để trống")
    Date guidanceDocDate;
}

