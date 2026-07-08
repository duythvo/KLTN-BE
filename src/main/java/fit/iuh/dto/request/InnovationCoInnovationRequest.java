package fit.iuh.dto.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

public record InnovationCoInnovationRequest (
     String coInnovatorFullName,
     String coInnovatorDepartmentName,
     String contactInfo
    ){}
