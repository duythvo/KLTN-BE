package fit.iuh.shared.controller.user;

import fit.iuh.shared.dto.request.auth.ChangePasswordRequest;
import fit.iuh.shared.dto.request.auth.PasswordCreationRequest;
import fit.iuh.shared.dto.request.user.UserCreationRequest;
import fit.iuh.shared.dto.request.user.UserUpdateRequest;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.dto.response.PageResponse;
import fit.iuh.shared.dto.response.auth.UserResponse;
import fit.iuh.shared.service.user.UserService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
@SecurityRequirement(name = "bearer-key")
public class UserController {
    UserService userService;

    @PostMapping
    ApiResponse<UserResponse> createUser(@RequestBody @Valid UserCreationRequest request) {
        return ApiResponse.<UserResponse>builder()
                .result(userService.createUser(request))
                .build();
    }

    @GetMapping
    ApiResponse<PageResponse<UserResponse>> getUsers(@RequestParam(required = false) String keyword,
                                                     @RequestParam(required = false) String departmentId,
                                                     @RequestParam(required = false) String roleName,
                                                     @RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "10") int size) {
        Pageable pageable = PageRequest.of(page, size);
        return ApiResponse.<PageResponse<UserResponse>>builder()
                .result(userService.getUsers(keyword, departmentId, roleName, pageable))
                .build();
    }

    @GetMapping("/my-info")
    ApiResponse<UserResponse> getMyInfo() {
        return ApiResponse.<UserResponse>builder()
                .result(userService.getMyInfo())
                .build();
    }

    @PutMapping("/my-signature")
    ApiResponse<UserResponse> updateMySignature(@RequestBody java.util.Map<String, String> body) {
        String signatureUrl = body.get("signatureUrl");
        return ApiResponse.<UserResponse>builder()
                .result(userService.updateMySignature(signatureUrl))
                .build();
    }

    @PostMapping("/create-password")
    ApiResponse<Void> createPassword(@RequestBody @Valid PasswordCreationRequest request) {
        userService.createPassword(request);
        return ApiResponse.<Void>builder()
                .message("Password has been created, you could use it to log-in")
                .build();
    }

    @GetMapping("/{userId}")
    ApiResponse<UserResponse> getUser(@PathVariable("userId") String userId) {
        return ApiResponse.<UserResponse>builder()
                .result(userService.getUser(userId))
                .build();
    }

    @GetMapping("/by-personal-id/{personalId}")
    ApiResponse<UserResponse> getUserByPersonalId(@PathVariable("personalId") String personalId) {
        return ApiResponse.<UserResponse>builder()
                .result(userService.getUser(personalId))
                .build();
    }

    @DeleteMapping("/{userId}")
    ApiResponse<String> deleteUser(@PathVariable String userId) {
        userService.deleteUser(userId);
        return ApiResponse.<String>builder().result("Account has been disabled; linked records retained").build();
    }

    @PutMapping("/{userId}")
    ApiResponse<UserResponse> updateUser(@PathVariable String userId, @RequestBody @Valid UserUpdateRequest request) {
        return ApiResponse.<UserResponse>builder()
                .result(userService.updateUser(userId, request))
                .build();
    }

    @PutMapping("/change-password")
    ApiResponse<String> changePassword(@RequestBody @Valid ChangePasswordRequest request) {
        String personalId = SecurityContextHolder.getContext().getAuthentication().getName();
        userService.changePassword(personalId, request);
        return ApiResponse.<String>builder()
                .result("Password has been changed")
                .build();
    }

    @PutMapping("/{userId}/change-password")
    ApiResponse<String> changePasswordById(@PathVariable("userId") String userId, @RequestBody @Valid ChangePasswordRequest request) {
        userService.changePassword(userId, request);
        return ApiResponse.<String>builder()
                .result("Password has been changed")
                .build();
    }

}
