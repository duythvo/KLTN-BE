package fit.iuh.shared.validator;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * Mật khẩu hợp lệ: ít nhất 8 ký tự, có chữ thường, chữ hoa, số, ký tự đặc biệt; tối đa 72 byte
 * (giới hạn của BCrypt).
 */
public class PasswordValidator implements ConstraintValidator<PasswordConstraint, String> {
    private static final String PASSWORD_REGEX =
            "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^a-zA-Z0-9\\s]).{8,}$";

    @Override
    public boolean isValid(String password, ConstraintValidatorContext context) {

        if (password == null
                || password.trim().isEmpty()
                || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
            return false;

        return password.matches(PASSWORD_REGEX);
    }
}
