package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.engine.enums.MonthlyRatingGrade;
import lombok.*;
import lombok.experimental.FieldDefaults;

/**
 * Một ô trong lưới 12 tháng của năm học (Tháng 8 → Tháng 7 năm sau).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class MonthlyRatingItemDto {
    Integer month;
    Integer year;
    /** null nếu tháng chưa có kết quả bình xét. */
    MonthlyRatingGrade grade;
    /** false nếu tháng nằm trước ngày tuyển dụng (không thuộc thời gian làm việc). */
    Boolean employed;
    /** true: tháng 7 chưa có điểm, tạm tính loại A (không có kỷ luật trong tháng); điểm thật ban hành sau sẽ thay. */
    Boolean provisional;
}
