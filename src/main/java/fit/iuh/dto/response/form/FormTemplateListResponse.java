package fit.iuh.dto.response.form;

import fit.iuh.entity.enums.TemplateStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Date;

/**
 * Summary response DTO for listing form templates (without field details).
 */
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
    Date createdAt;
    String createdBy;
}
