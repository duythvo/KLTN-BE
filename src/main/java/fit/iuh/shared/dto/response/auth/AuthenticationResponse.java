package fit.iuh.shared.dto.response.auth;

import lombok.Builder;

/** Kết quả đăng nhập: token. */
@Builder
public record AuthenticationResponse(String token, boolean authenticated, UserResponse user) {}
