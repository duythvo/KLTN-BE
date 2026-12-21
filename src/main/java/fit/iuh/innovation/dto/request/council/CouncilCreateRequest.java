package fit.iuh.innovation.dto.request.council;

import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.Date;
import java.util.List;

/** Yêu cầu lập một hội đồng: tên, mã (tùy chọn), cấp, khoa, đợt, lịch làm việc và thành viên. */
public record CouncilCreateRequest(
        String code,
        @NotBlank(message = "Tên hội đồng không được để trống") String name,
        Date finishAt,
        @NotNull(message = "Cấp hội đồng không được để trống") ReviewCouncilLevelEnum level,
        String departmentId,
        @NotBlank(message = "Đợt sáng kiến không được để trống") String roundId,
        @NotNull(message = "Danh sách thành viên không được để trống")
                @Size(min = 3, message = "Hội đồng phải có tối thiểu 3 thành viên")
                @Valid
                List<CouncilMemberCreateRequest> members,

        /** Ngày bắt đầu làm việc. Bỏ trống → lấy ngày bắt đầu giai đoạn chấm tương ứng. */
        Date startDate,

        /**
         * Ngày kết thúc làm việc. Bỏ trống → lấy finishAt (API cũ) hoặc ngày kết thúc giai đoạn
         * chấm.
         */
        Date endDate) {
    /** Tương thích client cũ (chưa gửi startDate/endDate). */
    public CouncilCreateRequest(
            String code,
            String name,
            Date finishAt,
            ReviewCouncilLevelEnum level,
            String departmentId,
            String roundId,
            List<CouncilMemberCreateRequest> members) {
        this(code, name, finishAt, level, departmentId, roundId, members, null, null);
    }
}
