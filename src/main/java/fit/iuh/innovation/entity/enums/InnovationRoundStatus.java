package fit.iuh.innovation.entity.enums;

/** Trạng thái đợt sáng kiến. */
public enum InnovationRoundStatus {
    /** Nháp: đang cấu hình, sửa tự do. */
    DRAFT,
    /** Đang hoạt động: chỉ được gia hạn. */
    ACTIVE,
    /** Hoàn tất (đã qua ngày kết thúc). */
    COMPLETE,
    /** Đã vô hiệu. */
    DISABLED
}
