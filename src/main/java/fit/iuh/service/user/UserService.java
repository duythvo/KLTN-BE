package fit.iuh.service.user;

import fit.iuh.dto.request.auth.ChangePasswordRequest;
import fit.iuh.dto.request.auth.PasswordCreationRequest;
import fit.iuh.dto.request.user.UserCreationRequest;
import fit.iuh.dto.request.user.UserUpdateRequest;
import fit.iuh.dto.response.PageResponse;
import fit.iuh.dto.response.auth.UserResponse;
import org.springframework.data.domain.Pageable;

public interface UserService {
    UserResponse createUser(UserCreationRequest request);

    UserResponse getMyInfo();

    void createPassword(PasswordCreationRequest request);

    UserResponse updateUser(String userId, UserUpdateRequest request);

    void deleteUser(String id);

    PageResponse<UserResponse> getUsers(String keyword, String departmentId, String roleName, Pageable pageable);

    UserResponse getUser(String id);

    void changePassword(String personalId, ChangePasswordRequest request);

}
