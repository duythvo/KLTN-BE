package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.entity.MonthlyRatingBatch;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;
import java.util.List;

/** Một lô điểm tháng (kèm danh sách điểm khi xem chi tiết để TC-HC xem trước trước khi ban hành). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class MonthlyRatingBatchDto {
    String id;
    String periodId;
    String departmentId;
    /** "Toàn trường" khi departmentId null. */
    String departmentName;
    MonthlyRatingBatch.Status status;
    String sourceFileName;
    int itemCount;
    int staffCount;
    String submittedBy;
    Instant submittedAt;
    String reviewedBy;
    Instant reviewedAt;
    String rejectReason;
    /** Chỉ có khi xem chi tiết một lô. */
    List<MonthlyRatingResponseDto> items;
}
