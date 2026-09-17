package fit.iuh.dto.request.council;

import fit.iuh.entity.enums.ReviewCouncilLevelEnum;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.Date;
import java.util.List;

public record CouncilCreateRequest(
        @NotBlank(message = "Tên hội đồng không được để trống")
        String name,

        Date finishAt,

        @NotNull(message = "Cấp hội đồng không được để trống")
        ReviewCouncilLevelEnum reviewCouncilLevel,

        String departmentId,

        List<String> memberIds,

        String chairpersonId,

        String secretaryId
) {
}