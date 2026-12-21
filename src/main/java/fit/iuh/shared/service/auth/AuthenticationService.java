package fit.iuh.shared.service.auth;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jwt.SignedJWT;
import fit.iuh.shared.dto.request.auth.AuthenticationRequest;
import fit.iuh.shared.dto.request.auth.IntrospectRequest;
import fit.iuh.shared.dto.request.auth.LogoutRequest;
import fit.iuh.shared.dto.request.auth.RefreshRequest;
import fit.iuh.shared.dto.response.auth.AuthenticationResponse;
import fit.iuh.shared.dto.response.auth.IntrospectResponse;
import fit.iuh.shared.entity.User;
import java.text.ParseException;

/** Xác thực: đăng nhập, kiểm tra / làm mới / thu hồi token. */
public interface AuthenticationService {
    IntrospectResponse introspect(IntrospectRequest request) throws JOSEException, ParseException;

    AuthenticationResponse authenticate(AuthenticationRequest request);

    void logout(LogoutRequest request) throws ParseException, JOSEException;

    AuthenticationResponse refreshToken(RefreshRequest request)
            throws ParseException, JOSEException;

    String generateToken(User user);

    SignedJWT verifyToken(String token, boolean isRefresh) throws JOSEException, ParseException;

    String buildScope(User user);
}
