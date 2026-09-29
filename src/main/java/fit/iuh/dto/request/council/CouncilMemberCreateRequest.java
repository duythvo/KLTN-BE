package fit.iuh.dto.request.council;

import fit.iuh.entity.enums.CouncilRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CouncilMemberCreateRequest(
        @NotBlank(message = "Mã người dùng không được để trống")
        String userId,

        @NotNull(message = "Vai trò trong hội đồng không được để trống")
        CouncilRole role
) {
}
