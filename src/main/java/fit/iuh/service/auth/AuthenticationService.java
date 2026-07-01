package fit.iuh.service.auth;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jwt.SignedJWT;
import fit.iuh.dto.request.AuthenticationRequest;
import fit.iuh.dto.request.IntrospectRequest;
import fit.iuh.dto.request.LogoutRequest;
import fit.iuh.dto.request.RefreshRequest;
import fit.iuh.dto.response.AuthenticationResponse;
import fit.iuh.dto.response.IntrospectResponse;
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
