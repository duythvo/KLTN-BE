package fit.iuh.innovation.service.council.support;

import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.shared.entity.User;

/**
 * Ai được ngồi hội đồng chấm sáng kiến: mọi giảng viên đang hoạt động (có vai trò GIANG_VIEN).
 * Quyết định 2026-12-14: giảng viên kiêm chức vụ (Quản trị viên khoa, QLKH…) và cả người lập hội
 * đồng vẫn được ngồi; tài khoản chỉ có vai trò quản trị (không phải giảng viên) thì không.
 */
public final class CouncilEligibility {
    private CouncilEligibility() {}

    /**
     * Giảng viên đang hoạt động. {@code creatorPersonalId} giữ để tương thích, không còn loại người
     * lập hội đồng.
     */
    public static boolean canSit(User user, String creatorPersonalId) {
        if (user == null || user.isDisabled() || user.getRoles() == null) return false;
        return user.getRoles().stream()
                .anyMatch(r -> PredefinedRole.GIANG_VIEN.equals(r.getName()));
    }

    /** Lý do không chọn được (để báo lỗi), hoặc null nếu chọn được. */
    public static String reason(User user, String creatorPersonalId) {
        if (canSit(user, creatorPersonalId)) return null;
        if (user != null && user.isDisabled())
            return user.getFullName() + " không chọn được vào hội đồng: tài khoản đang bị khoá.";
        return (user == null ? "Tài khoản" : user.getFullName())
                + " không chọn được vào hội đồng: chỉ chọn tài khoản có vai trò giảng viên.";
    }
}
