package fit.iuh.shared.dto.request.auth;

/** Yêu cầu đăng xuất (thu hồi token). */
public record LogoutRequest(String token) {}
