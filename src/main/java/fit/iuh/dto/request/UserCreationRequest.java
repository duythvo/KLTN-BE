package fit.iuh.dto.request;

import fit.iuh.validator.PasswordConstraint;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Past;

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
