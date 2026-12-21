package fit.iuh.innovation.entity.enums;

/** Trạng thái xét duyệt của sáng kiến (luồng Nộp → Khoa → Trường → Công nhận). */
public enum InnovationStatus {
    /** Bản nháp, chỉ tác giả thấy. */
    DRAFT,
    /** Đã nộp, chờ vào hội đồng Khoa. */
    SUBMITTED,
    /** Đang chờ hội đồng Khoa chấm. */
    PENDING_KHOA_REVIEW,
    /** Khoa đã duyệt (đạt cấp Khoa), chờ lên Trường. */
    KHOA_APPROVED,
    /** Khoa không duyệt. */
    KHOA_REJECTED,
    /** Đang chờ hội đồng Trường chấm. */
    PENDING_TRUONG_REVIEW,
    /** Trường đã duyệt, chờ quyết định công nhận. */
    TRUONG_APPROVED,
    /** Trường không duyệt. */
    TRUONG_REJECTED,
    /** Đã được công nhận (có quyết định công nhận). */
    FINAL_APPROVED,
}
