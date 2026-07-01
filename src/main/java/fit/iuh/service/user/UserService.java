package fit.iuh.service.user;

import fit.iuh.dto.request.PasswordCreationRequest;
import fit.iuh.dto.request.UserCreationRequest;
import fit.iuh.dto.request.UserUpdateRequest;
import fit.iuh.dto.response.UserResponse;
import org.springframework.security.access.prepost.PostAuthorize;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.List;

public interface UserService {
    UserResponse createUser(UserCreationRequest request);

    UserResponse getMyInfo();

    void createPassword(PasswordCreationRequest request);

    @PostAuthorize("returnObject.personalId == authentication.name")
    UserResponse updateUser(String userId, UserUpdateRequest request);

    @PreAuthorize("hasRole('ADMIN')")
    void deleteUser(String id);

    @PreAuthorize("hasRole('ADMIN')")
    List<UserResponse> getUsers();

    @PreAuthorize("hasRole('ADMIN')")
    UserResponse getUser(String id);
}
