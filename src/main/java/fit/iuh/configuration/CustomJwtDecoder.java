package fit.iuh.configuration;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.nimbusds.jose.JOSEException;
import fit.iuh.dto.request.auth.IntrospectRequest;
import fit.iuh.exception.AppException;
import fit.iuh.service.auth.AuthenticationService;
import jakarta.annotation.PostConstruct;
import org.jspecify.annotations.NullMarked;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Component;

import javax.crypto.spec.SecretKeySpec;
import java.text.ParseException;
import java.util.concurrent.TimeUnit;

@Component
public class CustomJwtDecoder implements JwtDecoder {

    @Value("${jwt.signerKey}")
    private String signerKey;

    @Autowired
    private AuthenticationService authenticationService;

    private volatile NimbusJwtDecoder nimbusJwtDecoder;

    /**
     * Cache kết quả introspect 5s trên RAM: mỗi request không còn phải gọi Redis
     * blacklist + verify chữ ký 2 lần. Token vừa logout bị chặn trễ tối đa 5s.
     * Giới hạn 5000 entry tránh phình RAM khi nhiều token khác nhau.
     */
    private final Cache<String, Boolean> tokenCache = Caffeine.newBuilder()
            .expireAfterWrite(5, TimeUnit.SECONDS)
            .maximumSize(5000)
            .build();

    @PostConstruct
    void init() {
        SecretKeySpec secretKeySpec = new SecretKeySpec(signerKey.getBytes(), "HS512");
        this.nimbusJwtDecoder = NimbusJwtDecoder.withSecretKey(secretKeySpec)
                .macAlgorithm(MacAlgorithm.HS512)
                .build();
    }

    @Override
    @NullMarked
    public Jwt decode(String token) throws JwtException {
        Boolean isValid = tokenCache.get(token, k -> {
            try {
                return authenticationService.introspect(
                        IntrospectRequest.builder().token(k).build()
                ).valid();
            } catch (AppException | JOSEException | ParseException e) {
                // Token sai / hết hạn / không parse được → cache false
                return false;
            }
            // RuntimeException (vd: Redis sập) KHÔNG bị bắt: không cache, lỗi lan ra như trước
        });
        if (Boolean.FALSE.equals(isValid)) {
            throw new JwtException("Token invalid or revoked");
        }
        return nimbusJwtDecoder.decode(token);
    }
}
