package fit.iuh.innovation.dto.response.form;

import fit.iuh.innovation.entity.enums.TemplateStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Date;
import java.util.List;

/**
 * Response DTO for a form template with all its configured fields.
 */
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
    List<FormFieldResponse> fields;
    String engineVersion;
    TemplateVersionInfo version;
}
