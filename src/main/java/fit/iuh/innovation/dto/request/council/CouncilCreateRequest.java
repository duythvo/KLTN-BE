package fit.iuh.innovation.dto.request.council;

import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Date;
import java.util.List;

public record CouncilCreateRequest(
        String code,

        @NotBlank(message = "Tên hội đồng không được để trống")
        String name,

        Date finishAt,

        @NotNull(message = "Cấp hội đồng không được để trống")
        ReviewCouncilLevelEnum level,

        String departmentId,

        @NotBlank(message = "Đợt sáng kiến không được để trống")
        String roundId,

        @NotNull(message = "Danh sách thành viên không được để trống")
        @Size(min = 3, message = "Hội đồng phải có tối thiểu 3 thành viên")
        @Valid
        List<CouncilMemberCreateRequest> members
) {
}