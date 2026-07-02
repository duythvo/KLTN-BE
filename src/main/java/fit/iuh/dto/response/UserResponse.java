package fit.iuh.dto.response;

import lombok.Builder;
import lombok.Data;
import lombok.Setter;

import java.util.Set;

@Builder
@Data
public class UserResponse {
    String id;
    String personalId;
    String email;
    String fullName;
    String phoneNumber;
    Boolean noPassword;
    String departmentName;
    Boolean isActive;
    Set<RoleResponse> roles;
}