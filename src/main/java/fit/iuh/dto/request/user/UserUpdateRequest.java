package fit.iuh.dto.request.user;

import java.util.List;

public record UserUpdateRequest(
        String fullName,
        String email,
        String phoneNumber,

        List<String> roles
) {
}
