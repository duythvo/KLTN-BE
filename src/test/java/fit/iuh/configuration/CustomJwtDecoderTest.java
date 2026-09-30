package fit.iuh.configuration;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import fit.iuh.dto.request.auth.IntrospectRequest;
import fit.iuh.dto.response.auth.IntrospectResponse;
import fit.iuh.service.auth.AuthenticationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.util.ReflectionTestUtils;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * P2: cache introspect 5s của CustomJwtDecoder — xác nhận introspect
 * (Redis blacklist + verify) chỉ gọi 1 lần cho các request lặp lại,
 * kết quả invalid được cache, còn RuntimeException thì KHÔNG được cache.
 */
@ExtendWith(MockitoExtension.class)
class CustomJwtDecoderTest {

    @Mock
    private AuthenticationService authenticationService;

    @InjectMocks
    private CustomJwtDecoder decoder;

    private String signerKey;

    @BeforeEach
    void setUp() {
        byte[] raw = new byte[64];
        new SecureRandom().nextBytes(raw);
        signerKey = Base64.getEncoder().encodeToString(raw);

        ReflectionTestUtils.setField(decoder, "signerKey", signerKey);
        decoder.init();
    }

    private String signValidToken() {
        try {
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .subject("admin")
                    .issueTime(new Date())
                    .expirationTime(new Date(System.currentTimeMillis() + 60_000L))
                    .jwtID(UUID.randomUUID().toString())
                    .build();
            SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS512), claims);
            jwt.sign(new MACSigner(signerKey.getBytes()));
            return jwt.serialize();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    void decode_validToken_introspectsOnlyOnce() throws Exception {
        when(authenticationService.introspect(any(IntrospectRequest.class)))
                .thenReturn(IntrospectResponse.builder().valid(true).build());
        String token = signValidToken();

        Jwt first = decoder.decode(token);
        Jwt second = decoder.decode(token);

        assertEquals("admin", first.getSubject());
        assertEquals(first.getTokenValue(), second.getTokenValue());
        verify(authenticationService, times(1)).introspect(any(IntrospectRequest.class));
    }

    @Test
    void decode_invalidToken_throwsAndCachesResult() throws Exception {
        when(authenticationService.introspect(any(IntrospectRequest.class)))
                .thenReturn(IntrospectResponse.builder().valid(false).build());
        String token = signValidToken();

        assertThrows(JwtException.class, () -> decoder.decode(token));
        assertThrows(JwtException.class, () -> decoder.decode(token));

        verify(authenticationService, times(1)).introspect(any(IntrospectRequest.class));
    }

    @Test
    void decode_introspectRuntimeException_isNotCached() throws Exception {
        when(authenticationService.introspect(any(IntrospectRequest.class)))
                .thenThrow(new RuntimeException("redis down"));
        String token = signValidToken();

        assertThrows(RuntimeException.class, () -> decoder.decode(token));
        assertThrows(RuntimeException.class, () -> decoder.decode(token));

        verify(authenticationService, times(2)).introspect(any(IntrospectRequest.class));
    }
}
