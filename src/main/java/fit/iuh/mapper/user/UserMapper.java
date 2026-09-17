package fit.iuh.mapper.user;

import fit.iuh.dto.request.user.UserCreationRequest;
import fit.iuh.dto.request.user.UserUpdateRequest;
import fit.iuh.dto.response.auth.UserResponse;
import fit.iuh.entity.User;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

import org.mapstruct.Mapper;
@Mapper(componentModel = "spring")
public interface UserMapper {
    User toUser(UserCreationRequest request);

    @Mapping(source = "department.departmentName", target = "departmentName")
    UserResponse toUserResponse(User user);

    @Mapping(target = "roles", ignore = true)
    @Mapping(source = "fullName", target = "fullName")
    @Mapping(source = "email", target = "email")
    @Mapping(source = "phoneNumber", target = "phoneNumber")
    void updateUser(@MappingTarget User user, UserUpdateRequest request);
}