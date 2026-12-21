package fit.iuh.shared.dto.request.auth;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Yêu cầu đổi mật khẩu của chính mình. */
public record ChangePasswordRequest(
        @NotBlank(message = "Mật khẩu hiện tại không được để trống") String oldPassword,
        @NotBlank(message = "Mật khẩu mới không được để trống")
                @Size(min = 5, message = "Mật khẩu mới phải có ít nhất 5 ký tự")
                String newPassword) {}
