package fit.iuh.dto.request;

import lombok.Builder;

@Builder
public record IntrospectRequest(
        String token
) {
}
