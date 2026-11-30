package fit.iuh.innovation.dto.request.form;

import jakarta.validation.constraints.NotBlank;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.web.multipart.MultipartFile;
import java.util.List;
import java.util.Map;

/**
 * Request DTO for generating a document.
 */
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
     * Map of fieldKey -> value.
     * Value can be a String, or a complex object (like a List of Maps for a table).
     */
    Map<String, Object> formData;
    SourceContext context;

    /** true = "Lưu nháp": lưu giá trị đang điền dở (không kiểm tra chặt); chỉ cho sáng kiến đang nháp. */
    Boolean draft;

    public DocumentGenerateRequest(String innovationId,String formTemplateId,String templateVersionId,Map<String,Object> formData) {
        this(innovationId,formTemplateId,templateVersionId,formData,null,null);
    }
}
