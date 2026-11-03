package fit.iuh.innovation.dto.response.form;

import fit.iuh.innovation.entity.enums.TemplateStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Date;
import java.util.List;

/**
 * Response DTO returned after uploading a .docx template.
 * Contains the template ID and the list of detected placeholders.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class FormTemplateUploadResponse {
    String id;
    String name;
    String originalFileName;
    TemplateStatus status;
    List<PlaceholderInfoResponse> placeholders;
}
