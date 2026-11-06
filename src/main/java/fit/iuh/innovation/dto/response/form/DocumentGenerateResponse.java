package fit.iuh.innovation.dto.response.form;

import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class DocumentGenerateResponse {
    String generatedDocumentId;
    String docxPresignedUrl;
    String pdfPresignedUrl;
    String templateVersionId;
}
