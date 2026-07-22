package fit.iuh.dto.request.auth;

import fit.iuh.validator.PasswordConstraint;
import jakarta.validation.constraints.NotBlank;

public record ChangePasswordRequest (
        @NotBlank
        String oldPassword,
        @NotBlank
        @PasswordConstraint
        String newPassword
){}
