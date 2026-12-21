package fit.iuh.shared.dto.request.auth;

import lombok.Builder;

/** Yêu cầu kiểm tra token còn hiệu lực. */
@Builder
public record IntrospectRequest(String token) {}
