package fit.iuh.dto.request.auth;

public record AuthenticationRequest(
        String personalId,
        String password
) {
}
