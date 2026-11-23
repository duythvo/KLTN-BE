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
    /** Họ tên người nạp (chủ lô nháp). */
    String submittedByName;
    Instant submittedAt;
    String reviewedBy;
    Instant reviewedAt;
    String rejectReason;
    /** Chỉ có khi xem chi tiết một lô. */
    List<MonthlyRatingResponseDto> items;
    /** Người trong tệp có tháng để trống (tháng không được đánh giá) và trạng thái xác nhận. Chỉ có khi xem chi tiết. */
    List<MissingMonths> missing;
    /** Cán bộ của đơn vị không có trong tệp — chỉ cảnh báo. Chỉ có khi xem chi tiết lô của đơn vị. */
    List<String> notInFile;
    /** Số người có tháng trống chưa được xác nhận (gửi được khi = 0). */
    int unconfirmedCount;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class MissingMonths {
        String userId;
        String personalId;
        String fullName;
        /** Tháng trống theo thứ tự năm học (8…12, 1…7). */
        List<Integer> months;
        boolean confirmed;
        String confirmedBy;
        String confirmedAt;
    }
}
