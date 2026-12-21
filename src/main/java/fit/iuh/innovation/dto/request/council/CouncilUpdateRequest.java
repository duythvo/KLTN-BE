package fit.iuh.innovation.dto.request.council;

import fit.iuh.innovation.entity.enums.CouncilStatus;
import jakarta.validation.constraints.NotBlank;
import java.util.Date;

/**
 * Yêu cầu cập nhật hội đồng: tên, lịch làm việc, trạng thái (trường nào không gửi thì giữ nguyên).
 */
public record CouncilUpdateRequest(
        @NotBlank(message = "Tên hội đồng không được để trống") String name,
        Date finishAt,
        CouncilStatus status,

        /** Đổi ngày bắt đầu làm việc (null = giữ nguyên). */
        Date startDate,

        /** Đổi ngày kết thúc làm việc (null = giữ nguyên / lấy từ finishAt). */
        Date endDate) {
    /** Tương thích client cũ. */
    public CouncilUpdateRequest(String name, Date finishAt, CouncilStatus status) {
        this(name, finishAt, status, null, null);
    }

    public boolean changesSchedule() {
        return startDate != null || endDate != null || finishAt != null;
    }
}
