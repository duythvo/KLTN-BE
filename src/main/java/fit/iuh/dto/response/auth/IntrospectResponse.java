package fit.iuh.dto.response.auth;

import lombok.Builder;

@Builder
public record IntrospectResponse(
        boolean valid
) {
}
