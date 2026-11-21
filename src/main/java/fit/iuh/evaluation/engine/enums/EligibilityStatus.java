package fit.iuh.evaluation.engine.enums;

/**
 * Kết quả thẩm định một danh hiệu thi đua.
 */
public enum EligibilityStatus {
    /** Đạt toàn bộ tiêu chuẩn với dữ liệu hiện có. */
    ELIGIBLE,
    /** Vi phạm ít nhất một tiêu chuẩn; dữ liệu bổ sung không thể làm thay đổi kết quả. */
    INELIGIBLE,
    /**
     * Chưa vi phạm tiêu chuẩn nào nhưng còn thiếu dữ liệu (tháng chưa có kết quả xếp loại,
     * chưa có mức xếp loại năm) nên chưa thể kết luận.
     */
    PENDING_DATA
}
