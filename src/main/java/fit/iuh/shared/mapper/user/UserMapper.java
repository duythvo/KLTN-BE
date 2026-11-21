package fit.iuh.shared.mapper.user;

import fit.iuh.shared.dto.request.user.UserCreationRequest;
import fit.iuh.shared.dto.request.user.UserUpdateRequest;
import fit.iuh.shared.dto.response.auth.UserResponse;
import fit.iuh.shared.entity.User;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import org.mapstruct.Mapper;
@Mapper(componentModel = "spring")
public interface UserMapper {
    @Mapping(target = "roles", ignore = true)
    User toUser(UserCreationRequest request);

    @Mapping(source = "department.departmentName", target = "departmentName")
    @Mapping(source = "department.id", target = "departmentId")
    @Mapping(target = "isActive", expression = "java(!user.isDisabled())")
    UserResponse toUserResponse(User user);

    @Mapping(target = "roles", ignore = true)
    // set by UserServiceImpl.updateUser, admins only
    @Mapping(target = "isManager", ignore = true)
    @Mapping(target = "isPartyMember", ignore = true)
    @Mapping(target = "partyCellId", ignore = true)
    @Mapping(target = "hireDate", ignore = true)
    @Mapping(target = "isEvaluationSubject", ignore = true)
    @org.mapstruct.BeanMapping(nullValuePropertyMappingStrategy = org.mapstruct.NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(source = "fullName", target = "fullName")
    @Mapping(source = "email", target = "email")
    @Mapping(source = "phoneNumber", target = "phoneNumber")
    void updateUser(@MappingTarget User user, UserUpdateRequest request);
}
