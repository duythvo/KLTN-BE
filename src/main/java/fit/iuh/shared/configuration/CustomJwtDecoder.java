package fit.iuh.shared.configuration;

import fit.iuh.shared.dto.request.auth.IntrospectRequest;
import fit.iuh.shared.service.auth.AuthenticationService;
import java.util.Objects;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.NullMarked;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

/** Giải mã JWT: kiểm tra chữ ký và token chưa bị thu hồi (qua introspect) trước khi giải mã. */
@Component
public class CustomJwtDecoder implements JwtDecoder {

    @Value("${jwt.signerKey}")
    private String signerKey;

    @Autowired @Lazy private AuthenticationService authenticationService;

    private NimbusJwtDecoder nimbusJwtDecoder = null;

    @Override
    @NullMarked
    public Jwt decode(String token) throws JwtException {
        try {
            var response =
                    authenticationService.introspect(
                            IntrospectRequest.builder().token(token).build());
            if (!response.valid()) throw new JwtException("Token invalid");
        } catch (JwtException e) {
            throw e;
        } catch (Exception e) {
            throw new JwtException("Token validation failed: " + e.getMessage(), e);
        }
        if (Objects.isNull(nimbusJwtDecoder)) {
            SecretKeySpec secretKeySpec = new SecretKeySpec(signerKey.getBytes(), "HS512");
            nimbusJwtDecoder =
                    NimbusJwtDecoder.withSecretKey(secretKeySpec)
                            .macAlgorithm(MacAlgorithm.HS512)
                            .build();
        }
        return nimbusJwtDecoder.decode(token);
    }
}
