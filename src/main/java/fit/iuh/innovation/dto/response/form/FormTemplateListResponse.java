package fit.iuh.innovation.dto.response.form;

import fit.iuh.innovation.entity.enums.TemplateStatus;
import java.util.Date;
import lombok.*;
import lombok.experimental.FieldDefaults;

/** Response tóm tắt để liệt kê biểu mẫu (không kèm chi tiết trường). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class FormTemplateListResponse {
    String id;
    String name;
    String description;
    String originalFileName;
    TemplateStatus status;
    String templateType;
    String targetAudience;
    Boolean isLibraryTemplate;
    int fieldCount;
    String engineVersion;
    String innovationRoundId;
    String innovationRoundName;
    Date createdAt;
    String createdBy;
}
