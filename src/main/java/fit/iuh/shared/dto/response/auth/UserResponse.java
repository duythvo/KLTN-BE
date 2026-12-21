package fit.iuh.shared.dto.response.auth;

import java.util.Set;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Thông tin người dùng trả về cho giao diện. */
@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserResponse {
    String id;
    String personalId;
    String email;
    String fullName;
    String phoneNumber;
    Boolean noPassword;
    String departmentName;
    String departmentId;
    Boolean isActive;
    String signatureUrl;
    Set<RoleResponse> roles;
}
