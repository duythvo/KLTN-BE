package fit.iuh.shared.dto.response.auth;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.util.Set;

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
    Boolean isManager;
    Boolean isPartyMember;
    String partyCellId;
    Boolean isEvaluationSubject;
    String signatureUrl;
    java.time.LocalDate hireDate;
    Set<RoleResponse> roles;
}