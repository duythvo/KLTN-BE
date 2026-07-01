package fit.iuh.dto.request;

import jakarta.validation.constraints.Size;

public record PasswordCreationRequest(
        @Size(min = 6, message = "INVALID_PASSWORD")
        String password
) {
}
