package fit.iuh.shared.configuration;

import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.exception.ErrorCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.awt.*;
import java.io.IOException;
import org.jspecify.annotations.NullMarked;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import tools.jackson.databind.ObjectMapper;

/** Trả lỗi 401 dạng ApiResponse khi request chưa xác thực. */
public class JwtAuthenticationEntryPoint implements AuthenticationEntryPoint {
    @Override
    @NullMarked
    public void commence(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException authException)
            throws IOException {
        ErrorCode errorCode = ErrorCode.UNAUTHENTICATED;

        response.setStatus(errorCode.getStatusCode().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        // without it the writer is ISO-8859-1 and "Chưa
        // xác thực" reaches the browser as "Ch?a xác th?c"
        response.setCharacterEncoding(java.nio.charset.StandardCharsets.UTF_8.name());

        ApiResponse<?> apiResponse =
                ApiResponse.builder()
                        .code(errorCode.getCode())
                        .message(errorCode.getMessage())
                        .build();

        ObjectMapper objectMapper = new ObjectMapper();

        response.getWriter().write(objectMapper.writeValueAsString(apiResponse));
        response.flushBuffer();
    }
}
