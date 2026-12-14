package fit.iuh.innovation.service.form;

import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * Mỗi module chỉ quản lý biểu mẫu của mình: mẫu đánh giá viên chức / thi đua (loại "EES:…") thuộc Phòng TC-HC,
 * mẫu sáng kiến thuộc Phòng QLKH-HTQT. Quản trị hệ thống làm được cả hai.
 */
public final class TemplateModuleAccess {
    private TemplateModuleAccess() {}

    public static final String EES_PREFIX = "EES:";
    static final Set<String> SUPER = Set.of("ROLE_ADMIN");
    static final String EES_ROLE = "ROLE_ADMIN_TCHC", INNOVATION_ROLE = "ROLE_QUAN_TRI_VIEN_QLKH_HTQT";

    public static boolean isEes(String templateType) {
        return templateType != null && templateType.toUpperCase().startsWith(EES_PREFIX);
    }

    private static Set<String> authorities() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null) return Set.of();
        return auth.getAuthorities().stream().map(GrantedAuthority::getAuthority).collect(Collectors.toSet());
    }

    private static final ThreadLocal<Boolean> SYSTEM = ThreadLocal.withInitial(() -> false);

    /**
     * Việc hệ thống tự làm thay người dùng (vd. chép Mẫu 3 từ thư viện vào đợt khi Khoa lập biên bản họp):
     * bỏ qua kiểm tra quyền quản lý mẫu trong phạm vi {@code job}. Quyền gọi chức năng phải kiểm ở controller.
     */
    public static <T> T asSystem(java.util.function.Supplier<T> job) {
        boolean previous = SYSTEM.get();
        SYSTEM.set(true);
        try { return job.get(); } finally { SYSTEM.set(previous); }
    }

    /** Người đang đăng nhập được sửa / xoá mẫu có loại này không. */
    public static boolean canManage(String templateType) {
        if (SYSTEM.get()) return true;
        var roles = authorities();
        if (roles.stream().anyMatch(SUPER::contains)) return true;
        return roles.contains(isEes(templateType) ? EES_ROLE : INNOVATION_ROLE);
    }

    public static void require(String templateType) {
        if (!canManage(templateType))
            throw new AppException(ErrorCode.UNAUTHORIZED, isEes(templateType)
                    ? "Chỉ Phòng TC-HC được quản lý biểu mẫu đánh giá viên chức / thi đua."
                    : "Chỉ Phòng QLKH-HTQT được quản lý biểu mẫu sáng kiến.");
    }

    /** Lưu phiên bản: không được đổi mẫu sang module khác. */
    public static void requireSameModule(String before, String after) {
        require(before);
        require(after);
        if (isEes(before) != isEes(after))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Không đổi được biểu mẫu giữa module sáng kiến và đánh giá viên chức.");
    }
}
