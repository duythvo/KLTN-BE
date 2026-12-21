package fit.iuh.innovation.event;

/** Sự kiện cho AI kiểm tra trùng — phát trong transaction nghiệp vụ, xử lý sau commit. */
public final class AiEvents {
    private AiEvents() {}

    /** Sáng kiến được nộp / sửa nội dung (tên, mô tả, biểu mẫu). */
    public record InnovationChanged(String innovationId) {}

    /** Sáng kiến bị xoá: gỡ khỏi kho đối chiếu. */
    public record InnovationDeleted(String innovationId) {}
}
