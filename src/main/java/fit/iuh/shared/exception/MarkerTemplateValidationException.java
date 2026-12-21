package fit.iuh.shared.exception;

import java.util.List;

/** Lỗi biểu mẫu / dữ liệu biểu mẫu không hợp lệ, kèm danh sách vấn đề cụ thể (trả 400). */
public class MarkerTemplateValidationException extends RuntimeException {
    private final List<String> issues;

    public MarkerTemplateValidationException(String message) {
        this(List.of(message));
    }

    public MarkerTemplateValidationException(List<String> issues) {
        super(String.join("; ", issues));
        this.issues = List.copyOf(issues);
    }

    public List<String> getIssues() {
        return issues;
    }
}
