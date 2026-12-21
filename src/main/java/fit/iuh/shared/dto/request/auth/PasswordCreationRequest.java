package fit.iuh.shared.dto.request.auth;

import jakarta.validation.constraints.Size;

/** Yêu cầu đặt mật khẩu. */
public record PasswordCreationRequest(
        @Size(min = 6, message = "INVALID_PASSWORD") String password) {}
