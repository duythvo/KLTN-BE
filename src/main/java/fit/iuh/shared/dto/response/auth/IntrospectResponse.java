package fit.iuh.shared.dto.response.auth;

import lombok.Builder;

@Builder
public record IntrospectResponse(
        boolean valid
) {
}
