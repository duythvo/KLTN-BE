package fit.iuh.innovation.dto.response.form;

import fit.iuh.innovation.entity.enums.TemplateStatus;
import java.util.Date;
import lombok.*;
import lombok.experimental.FieldDefaults;

/** Response biểu mẫu kèm toàn bộ trường đã cấu hình. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class FormTemplateDetailResponse {
    String id;
    String name;
    String description;
    String originalFileName;
    TemplateStatus status;
    String templateType;
    String targetAudience;
    Boolean isLibraryTemplate;
    String innovationRoundId;
    String innovationRoundName;
    Date createdAt;
    Date updatedAt;
    String createdBy;
    String engineVersion;
    TemplateVersionInfo version;
}
