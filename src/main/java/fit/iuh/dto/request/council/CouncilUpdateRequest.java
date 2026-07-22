package fit.iuh.dto.request.council;

import jakarta.validation.constraints.NotBlank;

import java.util.Date;

public record CouncilUpdateRequest(
        @NotBlank(message = "Tên hội đồng không được để trống")
        String name,

        Date finishAt
) {
}