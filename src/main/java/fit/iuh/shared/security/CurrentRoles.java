package fit.iuh.shared.security;

import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Vai trò của người đang đăng nhập, đọc từ token (đã mở rộng theo phân cấp: ADMIN bao gồm mọi vai trò — SecurityConfig).
 * Dùng thay cho đọc user.getRoles() trong DB khi kiểm tra quyền của chính người gọi: DB của admin chỉ có ADMIN.
 */
public final class CurrentRoles {
    private CurrentRoles() {}

    public static boolean has(String... roles) {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return false;
        for (var a : auth.getAuthorities())
            for (String r : roles)
                if (("ROLE_" + r).equals(a.getAuthority())) return true;
        return false;
    }

    public static boolean isAdmin() {
        return has("ADMIN");
    }
}
