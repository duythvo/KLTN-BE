package fit.iuh.shared.dto.request.auth;

import lombok.Builder;

@Builder
public record IntrospectRequest(
        String token
) {
}
