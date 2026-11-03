package fit.iuh.innovation.dto.request.council;

import jakarta.validation.constraints.NotBlank;

public record CouncilMemberRequest(
        @NotBlank(message = "Mã người dùng không được để trống")
        String userId
) {
}