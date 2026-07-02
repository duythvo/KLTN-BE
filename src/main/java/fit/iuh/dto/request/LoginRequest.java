package fit.iuh.dto.request;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest (
        @NotBlank
        String personalId,
        @NotBlank
        String password
){}
