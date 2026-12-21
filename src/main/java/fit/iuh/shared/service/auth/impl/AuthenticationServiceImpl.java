package fit.iuh.shared.service.auth.impl;

import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.nimbusds.oauth2.sdk.util.CollectionUtils;
import fit.iuh.shared.dto.request.auth.AuthenticationRequest;
import fit.iuh.shared.dto.request.auth.IntrospectRequest;
import fit.iuh.shared.dto.request.auth.LogoutRequest;
import fit.iuh.shared.dto.request.auth.RefreshRequest;
import fit.iuh.shared.dto.response.auth.AuthenticationResponse;
import fit.iuh.shared.dto.response.auth.IntrospectResponse;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.mapper.user.UserMapper;
import fit.iuh.shared.repository.user.UserRepository;
import fit.iuh.shared.service.auth.AuthenticationService;
import java.text.ParseException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.StringJoiner;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * Cài đặt {@link AuthenticationService}: JWT ký HS512, giới hạn đăng nhập sai và danh sách token bị
 * thu hồi lưu trên Redis.
 */
@Service
@Slf4j
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AuthenticationServiceImpl implements AuthenticationService {
    UserRepository userRepository;
    RedisTemplate<String, String> redisTemplate;
    PasswordEncoder passwordEncoder;
    UserMapper userMapper;

    @NonFinal
    @Autowired(required = false)
    CacheManager cacheManager;

    @NonFinal
    @Value("${jwt.signerKey}")
    protected String SIGNER_KEY;

    @NonFinal
    @Value("${jwt.valid-duration}")
    protected long VALID_DURATION;

    @NonFinal
    @Value("${jwt.refreshable-duration}")
    protected long REFRESHABLE_DURATION;

    @NonFinal private volatile JWSSigner cachedSigner;

    @NonFinal private volatile JWSVerifier cachedVerifier;

    private JWSSigner getSigner() {
        if (cachedSigner == null) {
            synchronized (this) {
                if (cachedSigner == null) {
                    try {
                        cachedSigner = new MACSigner(SIGNER_KEY.getBytes());
                    } catch (JOSEException e) {
                        throw new RuntimeException("Cannot init MACSigner", e);
                    }
                }
            }
        }
        return cachedSigner;
    }

    private JWSVerifier getVerifier() {
        if (cachedVerifier == null) {
            synchronized (this) {
                if (cachedVerifier == null) {
                    try {
                        cachedVerifier = new MACVerifier(SIGNER_KEY.getBytes());
                    } catch (JOSEException e) {
                        throw new RuntimeException("Cannot init MACVerifier", e);
                    }
                }
            }
        }
        return cachedVerifier;
    }

    @Override
    public IntrospectResponse introspect(IntrospectRequest request)
            throws JOSEException, ParseException {
        var token = request.token();
        boolean isValid = true;

        try {
            verifyToken(token, false);
        } catch (Exception e) {
            isValid = false;
        }
        return IntrospectResponse.builder().valid(isValid).build();
    }

    @Override
    public AuthenticationResponse authenticate(AuthenticationRequest request) {
        String failKey = "login-fail:" + request.personalId();
        if (Boolean.TRUE.equals(
                redisCall(() -> redisTemplate.hasKey("login-lock:" + request.personalId()))))
            throw new AppException(ErrorCode.LOGIN_TOO_MANY_ATTEMPTS);
        // cùng một lỗi cho tài khoản không tồn tại và sai mật khẩu, để không dò được mã tài khoản
        var user = userRepository.findByPersonalId(request.personalId()).orElse(null);
        boolean passwordOk =
                user != null && passwordEncoder.matches(request.password(), user.getPassword());
        if (!passwordOk) {
            recordFailedLogin(request.personalId());
            throw new AppException(
                    ErrorCode.UNAUTHENTICATED, "Mã số cá nhân hoặc mật khẩu không đúng.");
        }
        // chỉ người nhập đúng mật khẩu mới biết tài khoản đã bị khoá
        if (user.isDisabled())
            throw new AppException(
                    ErrorCode.UNAUTHENTICATED,
                    "Tài khoản đã bị khoá. Vui lòng liên hệ quản trị viên.");
        redisCall(() -> redisTemplate.delete(failKey));

        var token = generateToken(user);

        var userResponse = userMapper.toUserResponse(user);
        userResponse.setNoPassword(!StringUtils.hasText(user.getPassword()));

        // Nạp trước cache cho /users/my-info
        if (cacheManager != null) {
            try {
                var cache = cacheManager.getCache("user");
                if (cache != null) {
                    cache.put("me:" + user.getPersonalId(), userResponse);
                }
            } catch (Exception e) {
                log.debug("User cache pre-warm skipped: {}", e.getMessage());
            }
        }

        return AuthenticationResponse.builder()
                .token(token)
                .authenticated(true)
                .user(userResponse)
                .build();
    }

    static final int MAX_FAILED_LOGINS = 5;

    // sai mật khẩu 5 lần trong 15 phút thì khóa mã tài khoản 15 phút
    private void recordFailedLogin(String personalId) {
        String key = "login-fail:" + personalId;
        redisCall(
                () -> {
                    Long failures = redisTemplate.opsForValue().increment(key);
                    if (failures != null && failures == 1)
                        redisTemplate.expire(key, 15, TimeUnit.MINUTES);
                    if (failures != null && failures >= MAX_FAILED_LOGINS)
                        redisTemplate
                                .opsForValue()
                                .set("login-lock:" + personalId, "true", 15, TimeUnit.MINUTES);
                    return failures;
                });
    }

    // tạm thời: không có Redis thì bỏ qua giới hạn đăng nhập
    // (như danh sách token bị thu hồi), để chạy local vẫn được
    private <T> T redisCall(java.util.function.Supplier<T> call) {
        if (redisTemplate == null) return null;
        try {
            return call.get();
        } catch (Exception ex) {
            log.warn("Redis unavailable for login throttling: {}", ex.getMessage());
            return null;
        }
    }

    @Override
    public void logout(LogoutRequest request) throws ParseException, JOSEException {
        try {
            var signToken = verifyToken(request.token(), false);

            String jti = signToken.getJWTClaimsSet().getJWTID();
            Date expiryTime = signToken.getJWTClaimsSet().getExpirationTime();

            long ttl = expiryTime.toInstant().getEpochSecond() - Instant.now().getEpochSecond();

            if (ttl > 0 && redisTemplate != null) {
                try {
                    redisTemplate
                            .opsForValue()
                            .set("blacklist:" + jti, "true", ttl, TimeUnit.SECONDS);
                } catch (Exception ex) {
                    log.warn(
                            "Redis unavailable during logout blacklist write: {}", ex.getMessage());
                }
            }

        } catch (AppException exception) {
            log.info("Token already expired");
        }
    }

    @Override
    public AuthenticationResponse refreshToken(RefreshRequest request)
            throws ParseException, JOSEException {
        var signedJWT = verifyToken(request.token(), true);

        String jti = signedJWT.getJWTClaimsSet().getJWTID();

        Date expiry = signedJWT.getJWTClaimsSet().getExpirationTime();

        long ttl = expiry.toInstant().getEpochSecond() - Instant.now().getEpochSecond();

        if (ttl > 0 && redisTemplate != null) {
            try {
                redisTemplate.opsForValue().set("blacklist:" + jti, "true", ttl, TimeUnit.SECONDS);
            } catch (Exception ex) {
                log.warn(
                        "Redis unavailable during refreshToken blacklist write: {}",
                        ex.getMessage());
            }
        }

        var personalId = signedJWT.getJWTClaimsSet().getSubject();
        var user =
                userRepository
                        .findByPersonalId(personalId)
                        .orElseThrow(() -> new AppException(ErrorCode.UNAUTHENTICATED));

        var token = generateToken(user);

        var userResponse = userMapper.toUserResponse(user);
        userResponse.setNoPassword(!StringUtils.hasText(user.getPassword()));

        return AuthenticationResponse.builder()
                .token(token)
                .authenticated(true)
                .user(userResponse)
                .build();
    }

    @Override
    public String generateToken(User user) {
        JWSHeader header = new JWSHeader(JWSAlgorithm.HS512);

        JWTClaimsSet jwtClaimsSet =
                new JWTClaimsSet.Builder()
                        .subject(user.getPersonalId())
                        .issuer("sangkien-dgvc.io.vn")
                        .issueTime(new Date())
                        .expirationTime(
                                new Date(
                                        Instant.now()
                                                .plus(VALID_DURATION, ChronoUnit.SECONDS)
                                                .toEpochMilli()))
                        .jwtID(UUID.randomUUID().toString())
                        .claim("scope", buildScope(user))
                        .claim("tokenVersion", user.getTokenVersion())
                        .build();

        Payload payload = new Payload((jwtClaimsSet.toJSONObject()));

        JWSObject jwsObject = new JWSObject(header, payload);

        try {
            jwsObject.sign(getSigner());
            return jwsObject.serialize();
        } catch (JOSEException e) {
            log.error("Cannot generate token", e);
            throw new RuntimeException(e);
        }
    }

    @Override
    public SignedJWT verifyToken(String token, boolean isRefresh)
            throws JOSEException, ParseException {
        SignedJWT signedJWT = SignedJWT.parse(token);

        var verified = signedJWT.verify(getVerifier());

        Date expiryTime =
                isRefresh
                        ? Date.from(
                                signedJWT
                                        .getJWTClaimsSet()
                                        .getIssueTime()
                                        .toInstant()
                                        .plus(REFRESHABLE_DURATION, ChronoUnit.SECONDS))
                        : signedJWT.getJWTClaimsSet().getExpirationTime();

        if (!verified || expiryTime.before(new Date())) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }

        String jti = signedJWT.getJWTClaimsSet().getJWTID();

        if (redisTemplate != null) {
            try {
                Boolean exists = redisTemplate.hasKey("blacklist:" + jti);
                if (Boolean.TRUE.equals(exists)) {
                    throw new AppException(ErrorCode.UNAUTHENTICATED);
                }
            } catch (AppException e) {
                throw e;
            } catch (Exception e) {
                log.warn(
                        "Redis unavailable during verifyToken blacklist check: {}", e.getMessage());
            }
        }

        var user =
                userRepository
                        .findByPersonalId(signedJWT.getJWTClaimsSet().getSubject())
                        .orElseThrow(() -> new AppException(ErrorCode.UNAUTHENTICATED));
        var version = signedJWT.getJWTClaimsSet().getLongClaim("tokenVersion");
        if (user.isDisabled() || user.getTokenVersion() != (version == null ? 0L : version)) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }
        return signedJWT;
    }

    @Override
    public String buildScope(User user) {
        StringJoiner stringJoiner = new StringJoiner(" ");

        if (!CollectionUtils.isEmpty(user.getRoles()))
            user.getRoles()
                    .forEach(
                            role -> {
                                stringJoiner.add("ROLE_" + role.getName());
                                if (!CollectionUtils.isEmpty(role.getPermissions()))
                                    role.getPermissions()
                                            .forEach(
                                                    permission ->
                                                            stringJoiner.add(permission.getName()));
                            });

        return stringJoiner.toString();
    }
}
