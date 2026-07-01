package fit.iuh.dto.response;

import lombok.Builder;

@Builder
public record AuthenticationResponse(
        String token,
        boolean authenticated
) {
}
