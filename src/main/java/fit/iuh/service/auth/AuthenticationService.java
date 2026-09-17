package fit.iuh.service.auth;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jwt.SignedJWT;
import fit.iuh.dto.request.auth.AuthenticationRequest;
import fit.iuh.dto.request.auth.IntrospectRequest;
import fit.iuh.dto.request.auth.LogoutRequest;
import fit.iuh.dto.request.auth.RefreshRequest;
import fit.iuh.dto.response.auth.AuthenticationResponse;
import fit.iuh.dto.response.auth.IntrospectResponse;
import fit.iuh.entity.User;

import java.text.ParseException;

public interface AuthenticationService {
    IntrospectResponse introspect(IntrospectRequest request) throws JOSEException, ParseException;

    AuthenticationResponse authenticate(AuthenticationRequest request);

    void logout(LogoutRequest request) throws ParseException, JOSEException;

    AuthenticationResponse refreshToken(RefreshRequest request) throws ParseException, JOSEException;

    String generateToken(User user);

    SignedJWT verifyToken(String token, boolean isRefresh) throws JOSEException, ParseException;

    String buildScope(User user);
}
