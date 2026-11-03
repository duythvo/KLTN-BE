package fit.iuh.innovation.dto.request.council;

import fit.iuh.innovation.entity.enums.CouncilStatus;
import jakarta.validation.constraints.NotBlank;

import java.util.Date;

public record CouncilUpdateRequest(
        @NotBlank(message = "Tên hội đồng không được để trống")
        String name,

        Date finishAt,

        CouncilStatus status
) {
}