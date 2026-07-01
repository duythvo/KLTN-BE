package fit.iuh.dto.response;

import lombok.Builder;

@Builder
public record IntrospectResponse(
        boolean valid
) {
}
