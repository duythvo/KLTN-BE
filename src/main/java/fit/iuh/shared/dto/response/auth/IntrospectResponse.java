package fit.iuh.shared.dto.response.auth;

import lombok.Builder;

/** Kết quả kiểm tra token: còn hiệu lực hay không. */
@Builder
public record IntrospectResponse(boolean valid) {}
