package fit.iuh.innovation.dto.request;

import fit.iuh.innovation.entity.FormField;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

public record InnovationFormDataRequest (
    String formFieldId,
    String value
){}
