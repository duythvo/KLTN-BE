package fit.iuh.dto.request;

public record AuthenticationRequest(
        String personalId,
        String password
) {
}
