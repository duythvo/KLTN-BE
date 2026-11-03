package fit.iuh.shared.service.user;

import fit.iuh.shared.dto.request.auth.ChangePasswordRequest;
import fit.iuh.shared.dto.request.auth.PasswordCreationRequest;
import fit.iuh.shared.dto.request.user.UserCreationRequest;
import fit.iuh.shared.dto.request.user.UserUpdateRequest;
import fit.iuh.shared.dto.response.PageResponse;
import fit.iuh.shared.dto.response.auth.UserResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PostAuthorize;
import org.springframework.security.access.prepost.PreAuthorize;

public interface UserService {
    UserResponse createUser(UserCreationRequest request);

    UserResponse getMyInfo();

    void createPassword(PasswordCreationRequest request);

    @PostAuthorize("returnObject.personalId == authentication.name")
    UserResponse updateUser(String userId, UserUpdateRequest request);

    @PreAuthorize("hasRole('ADMIN')")
    void deleteUser(String id);

    @PreAuthorize("hasRole('ADMIN')")
    PageResponse<UserResponse> getUsers(String keyword, String departmentId, String roleName, Pageable pageable);

    @PreAuthorize("hasRole('ADMIN')")
    UserResponse getUser(String id);

    void changePassword(String personalId, ChangePasswordRequest request);

}
