package fit.iuh.shared.constant;

public class PredefinedRole {
    public static final String ADMIN_ROLE = "ADMIN";
    public static final String GIANG_VIEN = "GIANG_VIEN";
    /** Chuyên viên: viên chức không phải giảng viên (kê khai Mẫu 02), chỉ vào phân hệ Đánh giá. */
    public static final String CHUYEN_VIEN = "CHUYEN_VIEN";
    /** Quản trị viên khoa (đã gộp Trưởng khoa) — mỗi khoa đúng 1 người, là trưởng đơn vị (departments.head_user_id). */
    public static final String QUAN_TRI_VIEN_KHOA = "QUAN_TRI_VIEN_KHOA";
    public static final String TV_HOI_DONG = "TV_HOI_DONG";
    public static final String THU_KY = "THU_KY";
    public static final String QUAN_TRI_VIEN_QLKH_HTQT = "QUAN_TRI_VIEN_QLKH_HTQT";
    public static final String ADMIN_TCHC = "ADMIN_TCHC";
    public static final String BI_THU_CHI_BO = "BI_THU_CHI_BO";
    public static final String TV_HOI_DONG_TRUONG = "TV_HOI_DONG_TRUONG";
    public static final String CHU_TICH_HD_TRUONG = "CHU_TICH_HD_TRUONG";

    /** Vai trò vào được phân hệ Sáng kiến (ADMIN bao gồm mọi vai trò). */
    public static final String[] INNOVATION_ROLES = {GIANG_VIEN, QUAN_TRI_VIEN_KHOA, QUAN_TRI_VIEN_QLKH_HTQT, TV_HOI_DONG, THU_KY,
            TV_HOI_DONG_TRUONG, CHU_TICH_HD_TRUONG};
    /** Vai trò vào được phân hệ Đánh giá & Thi đua. */
    public static final String[] EVALUATION_ROLES = {GIANG_VIEN, CHUYEN_VIEN, QUAN_TRI_VIEN_KHOA, ADMIN_TCHC, BI_THU_CHI_BO,
            TV_HOI_DONG_TRUONG, CHU_TICH_HD_TRUONG};

    private PredefinedRole() {}
}
