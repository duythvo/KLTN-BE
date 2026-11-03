package fit.iuh.shared.dto.request.user;

import fit.iuh.shared.validator.PasswordConstraint;
import jakarta.validation.constraints.Email;

public record UserCreationRequest(
    String personalId,
    @PasswordConstraint
    String password,

    @Email
    String email,
    String fullName,
    String phoneNumber
) {
}
