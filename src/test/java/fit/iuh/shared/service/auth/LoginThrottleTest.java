package fit.iuh.shared.service.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import fit.iuh.shared.dto.request.auth.AuthenticationRequest;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.mapper.user.UserMapper;
import fit.iuh.shared.repository.user.UserRepository;
import fit.iuh.shared.service.auth.impl.AuthenticationServiceImpl;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.password.PasswordEncoder;

class LoginThrottleTest {
    @SuppressWarnings("unchecked")
    RedisTemplate<String, String> redis = mock(RedisTemplate.class);

    @SuppressWarnings("unchecked")
    ValueOperations<String, String> values = mock(ValueOperations.class);

    UserRepository users = mock(UserRepository.class);
    AuthenticationServiceImpl service =
            new AuthenticationServiceImpl(
                    users, redis, mock(PasswordEncoder.class), mock(UserMapper.class));

    AppException login() {
        when(redis.opsForValue()).thenReturn(values);
        when(users.findByPersonalId(anyString())).thenReturn(Optional.empty());
        return assertThrows(
                AppException.class,
                () -> service.authenticate(new AuthenticationRequest("gv01", "wrong")));
    }

    @Test
    void unknownAccountGetsSameErrorAsWrongPassword() {
        assertEquals(ErrorCode.UNAUTHENTICATED, login().getErrorCode());
    }

    @Test
    void fifthFailureLocksTheAccountId() {
        when(values.increment("login-fail:gv01")).thenReturn(5L);
        login();
        verify(values).set("login-lock:gv01", "true", 15, TimeUnit.MINUTES);
    }

    @Test
    void lockedAccountIdIsRejectedBeforePasswordCheck() {
        when(redis.hasKey("login-lock:gv01")).thenReturn(true);
        assertEquals(ErrorCode.LOGIN_TOO_MANY_ATTEMPTS, login().getErrorCode());
        verify(users, never()).findByPersonalId(anyString());
    }
}
