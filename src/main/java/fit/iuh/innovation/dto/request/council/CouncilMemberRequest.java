package fit.iuh.innovation.dto.request.council;

import jakarta.validation.constraints.NotBlank;

/** Yêu cầu thành viên hội đồng dạng cũ (hiện không còn dùng). */
public record CouncilMemberRequest(
        @NotBlank(message = "Mã người dùng không được để trống") String userId) {}
