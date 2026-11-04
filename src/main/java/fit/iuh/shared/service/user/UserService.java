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

    @PreAuthorize("hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG', 'TRUONG_DON_VI', 'THU_KY_DON_VI', 'ADMIN_TCHC', 'QUAN_TRI_VIEN_KHOA', 'TRUONG_KHOA', 'THU_KY') or isAuthenticated()")
    PageResponse<UserResponse> getUsers(String keyword, String departmentId, String roleName, Pageable pageable);

    @PreAuthorize("isAuthenticated()")
    UserResponse getUser(String id);

    void changePassword(String personalId, ChangePasswordRequest request);
}
