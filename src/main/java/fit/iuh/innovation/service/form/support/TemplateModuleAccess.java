package fit.iuh.innovation.service.form.support;

import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Quyền quản lý biểu mẫu sáng kiến: Phòng QLKH-HTQT và quản trị hệ thống. Loại mẫu "EES:…" (phân hệ
 * đánh giá viên chức, đã gỡ bỏ 2026-12-14) không còn tạo / sửa được.
 */
public final class TemplateModuleAccess {
    private TemplateModuleAccess() {}

    public static final String EES_PREFIX = "EES:";
    static final Set<String> MANAGERS = Set.of("ROLE_ADMIN", "ROLE_QUAN_TRI_VIEN_QLKH_HTQT");

    /** Loại mẫu thuộc phân hệ đánh giá viên chức đã gỡ ({@code EES:…}). */
    public static boolean isEes(String templateType) {
        return templateType != null && templateType.toUpperCase().startsWith(EES_PREFIX);
    }

    private static Set<String> authorities() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return Set.of();
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(Collectors.toSet());
    }

    private static final ThreadLocal<Boolean> SYSTEM = ThreadLocal.withInitial(() -> false);

    /**
     * Việc hệ thống tự làm thay người dùng (vd. chép Mẫu 3 từ thư viện vào đợt khi Khoa lập biên
     * bản họp): bỏ qua kiểm tra quyền quản lý mẫu trong phạm vi {@code job}. Quyền gọi chức năng
     * phải kiểm ở controller.
     */
    public static <T> T asSystem(java.util.function.Supplier<T> job) {
        boolean previous = SYSTEM.get();
        SYSTEM.set(true);
        try {
            return job.get();
        } finally {
            SYSTEM.set(previous);
        }
    }

    /** Người đang đăng nhập được sửa / xoá mẫu có loại này không. */
    public static boolean canManage(String templateType) {
        if (isEes(templateType)) return false;
        if (SYSTEM.get()) return true;
        return authorities().stream().anyMatch(MANAGERS::contains);
    }

    /** Chặn loại mẫu EES và người không có quyền quản lý biểu mẫu. */
    public static void require(String templateType) {
        if (isEes(templateType))
            throw new AppException(
                    ErrorCode.INVALID_REQUEST,
                    "Phân hệ đánh giá viên chức đã gỡ bỏ, không dùng loại biểu mẫu này.");
        if (!canManage(templateType))
            throw new AppException(
                    ErrorCode.UNAUTHORIZED, "Chỉ Phòng QLKH-HTQT được quản lý biểu mẫu sáng kiến.");
    }
}
