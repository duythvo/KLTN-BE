package fit.iuh.shared.dto.request.auth;

public record AuthenticationRequest(
        String personalId,
        String password
) {
}
