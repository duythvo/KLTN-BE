package fit.iuh.shared.controller.user;

import com.nimbusds.jose.JOSEException;
import fit.iuh.shared.dto.request.auth.AuthenticationRequest;
import fit.iuh.shared.dto.request.auth.IntrospectRequest;
import fit.iuh.shared.dto.request.auth.LogoutRequest;
import fit.iuh.shared.dto.request.auth.RefreshRequest;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.dto.response.auth.AuthenticationResponse;
import fit.iuh.shared.dto.response.auth.IntrospectResponse;
import fit.iuh.shared.service.auth.AuthenticationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.text.ParseException;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** REST API {@code /auth}: đăng nhập, làm mới token, kiểm tra token, đăng xuất. */
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Tag(name = "Authentication", description = "Authentication API")
@SecurityRequirement(name = "bearer-key")
public class AuthenticationController {
    AuthenticationService authenticationService;

    @PostMapping("/token")
    @Operation(
            summary = "Authenticate user and generate access token",
            description =
                    "This endpoint authenticates the user with the provided credentials and generates an access token.")
    ApiResponse<AuthenticationResponse> authenticate(@RequestBody AuthenticationRequest request) {
        var result = authenticationService.authenticate(request);
        return ApiResponse.<AuthenticationResponse>builder().result(result).build();
    }

    @PostMapping("/introspect")
    ApiResponse<IntrospectResponse> introspect(@RequestBody IntrospectRequest request)
            throws ParseException, JOSEException {
        var isValid = authenticationService.introspect(request);
        return ApiResponse.<IntrospectResponse>builder().result(isValid).build();
    }

    @PostMapping("/refresh")
    ApiResponse<AuthenticationResponse> refresh(@RequestBody RefreshRequest request)
            throws ParseException, JOSEException {
        var result = authenticationService.refreshToken(request);
        return ApiResponse.<AuthenticationResponse>builder().result(result).build();
    }

    @PostMapping("/logout")
    ApiResponse<Void> logout(@RequestBody LogoutRequest request)
            throws ParseException, JOSEException {
        authenticationService.logout(request);
        return ApiResponse.<Void>builder().build();
    }
}
