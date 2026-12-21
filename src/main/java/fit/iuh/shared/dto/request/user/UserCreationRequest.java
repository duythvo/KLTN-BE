package fit.iuh.shared.dto.request.user;

import fit.iuh.shared.validator.PasswordConstraint;
import jakarta.validation.constraints.Email;

/** Yêu cầu tạo người dùng. */
public record UserCreationRequest(
        @jakarta.validation.constraints.NotBlank String personalId,
        @PasswordConstraint String password,
        @Email String email,
        @jakarta.validation.constraints.NotBlank String fullName,
        String phoneNumber,
        java.util.List<String> roles,
        String departmentId) {}
