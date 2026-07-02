package fit.iuh.dto.request;

import fit.iuh.validator.PasswordConstraint;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest (
        @NotBlank
        String oldPassword,
        @NotBlank
        @PasswordConstraint
        String newPassword
){}
