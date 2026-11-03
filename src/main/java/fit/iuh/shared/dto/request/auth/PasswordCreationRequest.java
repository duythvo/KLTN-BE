package fit.iuh.shared.dto.request.auth;

import jakarta.validation.constraints.Size;

public record PasswordCreationRequest(
        @Size(min = 6, message = "INVALID_PASSWORD")
        String password
) {
}
