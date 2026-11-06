package fit.iuh.shared.controller.user;

import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.dto.response.auth.UserResponse;
import fit.iuh.shared.service.admin.AdminAccountService;
import fit.iuh.shared.validator.PasswordConstraint;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController @RequiredArgsConstructor
@RequestMapping("/admin/users")
@PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG')")
public class AdminAccountController {
    private final AdminAccountService accounts;
    public record StatusRequest(@NotNull Boolean active) {}
    public record ResetRequest(@PasswordConstraint String password) {}

    @PutMapping("/{id}/status")
    public ApiResponse<UserResponse> status(@PathVariable String id, @RequestBody @Valid StatusRequest request) {
        return ApiResponse.<UserResponse>builder().result(accounts.setActive(id, request.active())).build();
    }

    @PutMapping("/{id}/password")
    public ApiResponse<Void> reset(@PathVariable String id, @RequestBody @Valid ResetRequest request) {
        accounts.resetPassword(id, request.password());
        return ApiResponse.<Void>builder().build();
    }
}
