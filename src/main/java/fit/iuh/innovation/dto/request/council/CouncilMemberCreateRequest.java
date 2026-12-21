package fit.iuh.innovation.dto.request.council;

import fit.iuh.innovation.entity.enums.CouncilRole;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

/** Một thành viên khi lập / thêm vào hội đồng: người dùng và vai trò trong hội đồng. */
public record CouncilMemberCreateRequest(
        @NotBlank(message = "Mã người dùng không được để trống") String userId,
        @NotNull(message = "Vai trò trong hội đồng không được để trống") CouncilRole role) {}
