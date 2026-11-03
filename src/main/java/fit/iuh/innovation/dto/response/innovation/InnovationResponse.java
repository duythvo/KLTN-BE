package fit.iuh.innovation.dto.response.innovation;

import fit.iuh.innovation.dto.response.InnovationRoundResponse;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Date;

public record InnovationResponse (
        String id,
        String innovationName,
        String basicText,
        InnovationStatus status,
        Boolean isScore,
        Date createdAt,
        Date updatedAt,
        String createdBy,
        String updateBy,
        InnovationRoundResponse innovationRoundResponse){}
