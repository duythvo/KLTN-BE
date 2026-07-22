package fit.iuh.dto.response;

import fit.iuh.entity.enums.InnovationStatus;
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
