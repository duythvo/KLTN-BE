package fit.iuh.shared.service.admin;

import fit.iuh.shared.dto.response.auth.UserResponse;
import fit.iuh.shared.exception.*;

/** Quản trị tài khoản: khóa / mở và đặt lại mật khẩu. */
public interface AdminAccountService {
    UserResponse setActive(String id, boolean active);

    void resetPassword(String id, String password);
}
