package fit.iuh.innovation.service.council;

import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.shared.entity.User;

import java.util.Objects;
import java.util.Set;

/**
 * Ai được ngồi hội đồng chấm sáng kiến (quyết định 2026-12-11): chỉ giảng viên (có vai trò GIANG_VIEN);
 * không chọn người tạo hội đồng và mọi tài khoản quản trị (hệ thống, khoa, QLKH, TCHC) — họ không có trang chấm
 * hoặc đang quản lý chính hội đồng đó.
 */
public final class CouncilEligibility {
    static final Set<String> ADMIN_ROLES = Set.of(PredefinedRole.ADMIN_ROLE, PredefinedRole.QUAN_TRI_VIEN_KHOA,
            PredefinedRole.QUAN_TRI_VIEN_QLKH_HTQT, PredefinedRole.ADMIN_TCHC);

    private CouncilEligibility() {}

    /** Giảng viên đang hoạt động, không giữ vai trò quản trị nào và không phải người tạo hội đồng (mã cá nhân). */
    public static boolean canSit(User user, String creatorPersonalId) {
        if (user == null || user.isDisabled() || user.getRoles() == null) return false;
        if (creatorPersonalId != null && Objects.equals(creatorPersonalId, user.getPersonalId())) return false;
        boolean lecturer = user.getRoles().stream().anyMatch(r -> PredefinedRole.GIANG_VIEN.equals(r.getName()));
        boolean admin = user.getRoles().stream().anyMatch(r -> ADMIN_ROLES.contains(r.getName()));
        return lecturer && !admin;
    }

    /** Lý do không chọn được (để báo lỗi), hoặc null nếu chọn được. */
    public static String reason(User user, String creatorPersonalId) {
        if (canSit(user, creatorPersonalId)) return null;
        if (user != null && creatorPersonalId != null && Objects.equals(creatorPersonalId, user.getPersonalId()))
            return "Người tạo hội đồng không ngồi trong hội đồng của mình.";
        return (user == null ? "Tài khoản" : user.getFullName())
                + " không chọn được vào hội đồng: chỉ giảng viên, không phải tài khoản quản trị (hệ thống, khoa, QLKH, TCHC) hoặc bị khoá.";
    }
}
