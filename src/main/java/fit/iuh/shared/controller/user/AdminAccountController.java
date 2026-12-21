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

/** REST API {@code /admin/users}: quản trị khóa / mở tài khoản và đặt lại mật khẩu. */
@RestController
@RequiredArgsConstructor
@RequestMapping("/admin/users")
@PreAuthorize("hasAnyRole('ADMIN')")
public class AdminAccountController {
    private final AdminAccountService accounts;
    private final fit.iuh.shared.service.admin.UserImportService importer;

    public record StatusRequest(@NotNull Boolean active) {}

    public record ResetRequest(@PasswordConstraint String password) {}

    @PutMapping("/{id}/status")
    public ApiResponse<UserResponse> status(
            @PathVariable String id, @RequestBody @Valid StatusRequest request) {
        return ApiResponse.<UserResponse>builder()
                .result(accounts.setActive(id, request.active()))
                .build();
    }

    /** Nhập nhanh tài khoản từ Excel (file mẫu: GET /admin/users/import/template). */
    @PostMapping(
            value = "/import",
            consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<fit.iuh.shared.service.admin.UserImportService.Result> importUsers(
            @RequestParam("file") org.springframework.web.multipart.MultipartFile file,
            @RequestParam(value = "defaultPassword", required = false) String defaultPassword) {
        return ApiResponse.<fit.iuh.shared.service.admin.UserImportService.Result>builder()
                .result(importer.importUsers(file, defaultPassword))
                .build();
    }

    @GetMapping("/import/template")
    public org.springframework.http.ResponseEntity<byte[]> importTemplate() {
        return org.springframework.http.ResponseEntity.ok()
                .contentType(
                        org.springframework.http.MediaType.parseMediaType(
                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .header(
                        org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        org.springframework.http.ContentDisposition.attachment()
                                .filename("mau-nhap-nguoi-dung.xlsx")
                                .build()
                                .toString())
                .body(importer.template());
    }

    @PutMapping("/{id}/password")
    public ApiResponse<Void> reset(
            @PathVariable String id, @RequestBody @Valid ResetRequest request) {
        accounts.resetPassword(id, request.password());
        return ApiResponse.<Void>builder().build();
    }
}
