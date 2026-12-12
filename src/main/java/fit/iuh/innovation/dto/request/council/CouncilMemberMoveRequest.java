package fit.iuh.innovation.dto.request.council;

import fit.iuh.innovation.entity.enums.CouncilRole;
import jakarta.validation.constraints.NotBlank;

/** Chuyển một thành viên sang hội đồng khác cùng cấp, cùng đợt; {@code role} bỏ trống = Ủy viên. */
public record CouncilMemberMoveRequest(
        @NotBlank(message = "Chọn hội đồng nhận")
        String targetCouncilId,
        CouncilRole role
) {
}
