package fit.iuh.shared.constant;

public class PredefinedRole {
    public static final String ADMIN_ROLE = "ADMIN";
    public static final String GIANG_VIEN = "GIANG_VIEN";
    /** Quản trị viên khoa (đã gộp Trưởng khoa) — mỗi khoa đúng 1 người, là trưởng đơn vị (departments.head_user_id). */
    public static final String QUAN_TRI_VIEN_KHOA = "QUAN_TRI_VIEN_KHOA";
    public static final String TV_HOI_DONG = "TV_HOI_DONG";
    public static final String THU_KY = "THU_KY";
    public static final String QUAN_TRI_VIEN_QLKH_HTQT = "QUAN_TRI_VIEN_QLKH_HTQT";
    public static final String ADMIN_TCHC = "ADMIN_TCHC";
    public static final String BI_THU_CHI_BO = "BI_THU_CHI_BO";
    /**
     * 2026-11-27: TV_HOI_DONG, TV_HOI_DONG_TRUONG, CHU_TICH_HD_TRUONG không còn là vai trò tài khoản — thành viên / chủ tịch hội đồng
     * là tạm thời theo hội đồng (council_member, ees_school_council_members). Giữ hằng số cho mã cũ / mẫu ký cũ.
     */
    public static final String TV_HOI_DONG_TRUONG = "TV_HOI_DONG_TRUONG";
    public static final String CHU_TICH_HD_TRUONG = "CHU_TICH_HD_TRUONG";

    /** Vai trò vào được phân hệ Sáng kiến (ADMIN bao gồm mọi vai trò). */
    public static final String[] INNOVATION_ROLES = {GIANG_VIEN, QUAN_TRI_VIEN_KHOA, QUAN_TRI_VIEN_QLKH_HTQT, THU_KY};
    /** Vai trò vào được phân hệ Đánh giá & Thi đua. */
    public static final String[] EVALUATION_ROLES = {GIANG_VIEN, QUAN_TRI_VIEN_KHOA, ADMIN_TCHC, BI_THU_CHI_BO};

    private PredefinedRole() {}
}
