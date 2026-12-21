package fit.iuh.innovation.dto.request.form;

import jakarta.validation.constraints.NotBlank;
import java.util.Map;
import lombok.*;
import lombok.experimental.FieldDefaults;

/** Yêu cầu tạo văn bản từ biểu mẫu. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class DocumentGenerateRequest {

    /** Innovation ID */
    @NotBlank(message = "Innovation ID là bắt buộc")
    String innovationId;

    /** Template ID to use */
    @NotBlank(message = "Template ID là bắt buộc")
    String formTemplateId;

    String templateVersionId;

    /**
     * Map khóa trường → giá trị. Giá trị có thể là chuỗi, hoặc đối tượng phức tạp (vd. danh sách
     * Map cho một bảng).
     */
    Map<String, Object> formData;

    SourceContext context;

    /**
     * true = "Lưu nháp": lưu giá trị đang điền dở (không kiểm tra chặt); chỉ cho sáng kiến đang
     * nháp.
     */
    Boolean draft;

    public DocumentGenerateRequest(
            String innovationId,
            String formTemplateId,
            String templateVersionId,
            Map<String, Object> formData) {
        this(innovationId, formTemplateId, templateVersionId, formData, null, null);
    }
}
