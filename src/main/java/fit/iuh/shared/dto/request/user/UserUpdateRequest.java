package fit.iuh.shared.dto.request.user;

import java.util.List;

/** Yêu cầu cập nhật người dùng. */
public record UserUpdateRequest(
        String fullName,
        @jakarta.validation.constraints.Email String email,
        String phoneNumber,
        List<String> roles) {}
