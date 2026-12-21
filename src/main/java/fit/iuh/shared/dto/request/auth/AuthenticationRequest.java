package fit.iuh.shared.dto.request.auth;

/** Thông tin đăng nhập: mã nhân sự và mật khẩu. */
public record AuthenticationRequest(String personalId, String password) {}
