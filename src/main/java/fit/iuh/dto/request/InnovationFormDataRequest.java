package fit.iuh.dto.request;

import fit.iuh.entity.FormField;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

public record InnovationFormDataRequest (
    String formFieldId,
    String value
){}
