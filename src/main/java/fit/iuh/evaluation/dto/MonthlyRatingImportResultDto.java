package fit.iuh.evaluation.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class MonthlyRatingImportResultDto {
    int totalRows;
    int successCount;
    int errorCount;
    @Builder.Default
    List<RowErrorDto> errors = new ArrayList<>();

    /** Lô được tạo (null nếu cả tệp bị từ chối). */
    String batchId;
    /** SUBMITTED (Thư ký nạp, chờ TC-HC duyệt) hoặc PUBLISHED (TC-HC nạp, ban hành ngay). */
    fit.iuh.evaluation.entity.MonthlyRatingBatch.Status batchStatus;
    /** Thông điệp tóm tắt cho người nạp. */
    String message;
    /** Họ tên người có ô xếp loại để trống (không tính tháng trước ngày tuyển dụng). */
    @Builder.Default
    List<String> blankStaff = new ArrayList<>();
    /** true: tệp có ô trống, chưa nạp — người nạp xác nhận rồi gửi lại với allowBlank=true. */
    boolean needsBlankConfirm;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class RowErrorDto {
        int rowNumber;
        String personalId;
        /** Họ tên trong hệ thống (rỗng nếu mã không tồn tại → hiển thị mã). */
        String fullName;
        String reason;
    }
}

