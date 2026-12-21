package fit.iuh.shared.constant;

/** Tên các vai trò tài khoản dùng trong hệ thống. */
public class PredefinedRole {
    public static final String ADMIN_ROLE = "ADMIN";
    public static final String GIANG_VIEN = "GIANG_VIEN";

    /**
     * Quản trị viên khoa (đã gộp Trưởng khoa) — mỗi khoa đúng 1 người, là trưởng đơn vị
     * (departments.head_user_id).
     */
    public static final String QUAN_TRI_VIEN_KHOA = "QUAN_TRI_VIEN_KHOA";

    public static final String TV_HOI_DONG = "TV_HOI_DONG";
    public static final String THU_KY = "THU_KY";
    public static final String QUAN_TRI_VIEN_QLKH_HTQT = "QUAN_TRI_VIEN_QLKH_HTQT";

    /** Vai trò vào được phân hệ Sáng kiến (ADMIN bao gồm mọi vai trò). */
    public static final String[] INNOVATION_ROLES = {
        GIANG_VIEN, QUAN_TRI_VIEN_KHOA, QUAN_TRI_VIEN_QLKH_HTQT, THU_KY
    };

    private PredefinedRole() {}
}
