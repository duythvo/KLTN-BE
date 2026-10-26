package fit.iuh.dto.response.auth;

import lombok.Builder;

@Builder
public record AuthenticationResponse(
        String token,
        boolean authenticated,
        UserResponse user
) {
}

