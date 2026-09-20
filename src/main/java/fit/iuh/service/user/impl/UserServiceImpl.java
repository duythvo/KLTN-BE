package fit.iuh.service.user.impl;

import fit.iuh.constant.PredefinedRole;
import fit.iuh.dto.request.auth.ChangePasswordRequest;
import fit.iuh.dto.request.auth.PasswordCreationRequest;
import fit.iuh.dto.request.user.UserCreationRequest;
import fit.iuh.dto.request.user.UserUpdateRequest;
import fit.iuh.dto.response.PageResponse;
import fit.iuh.dto.response.auth.UserResponse;
import fit.iuh.entity.Role;
import fit.iuh.entity.User;
import fit.iuh.exception.AppException;
import fit.iuh.exception.ErrorCode;
import fit.iuh.mapper.user.UserMapper;
import fit.iuh.repository.user.RoleRepository;
import fit.iuh.repository.user.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PostAuthorize;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.HashSet;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class UserServiceImpl implements fit.iuh.service.user.UserService {
    UserRepository userRepository;
    UserMapper userMapper;
    PasswordEncoder passwordEncoder;
    private final RoleRepository roleRepository;

    @Override
    @CacheEvict(value = "users", allEntries = true)
    public UserResponse createUser(UserCreationRequest request) {
        if (userRepository.existsByPersonalId(request.personalId())) throw new AppException(ErrorCode.USER_EXISTED);

        User user = userMapper.toUser(request);
        user.setPassword(passwordEncoder.encode(request.password()));

        HashSet<Role> roles = new HashSet<>();
        roleRepository.findById(PredefinedRole.USER_ROLE).ifPresent(roles::add);

        user.setRoles(roles);

        return userMapper.toUserResponse(userRepository.save(user));
    }

    @Override
    @Cacheable(value = "user", key = "'me:' + T(org.springframework.security.core.context.SecurityContextHolder).getContext().getAuthentication().getName()")
    public UserResponse getMyInfo() {
        var context = SecurityContextHolder.getContext();
        String name = context.getAuthentication().getName();

        User user = userRepository.findByPersonalId(name).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        var userResponse = userMapper.toUserResponse(user);

        userResponse.setNoPassword(!StringUtils.hasText(user.getPassword()));

        return userResponse;
    }

    @Override
    @CacheEvict(value = "user", allEntries = true)
    public void createPassword(PasswordCreationRequest request) {
        var context = SecurityContextHolder.getContext();
        String personalId = context.getAuthentication().getName();

        User user = userRepository.findByPersonalId(personalId).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        if (StringUtils.hasText(user.getPassword())) throw new AppException(ErrorCode.PASSWORD_EXISTED);

        user.setPassword(passwordEncoder.encode(request.password()));
        userRepository.save(user);
    }

    @PostAuthorize("returnObject.personalId == authentication.name")
    @Override
    @CacheEvict(value = "users", allEntries = true)
    public UserResponse updateUser(String userId, UserUpdateRequest request) {
        User user = userRepository.findById(userId).orElseThrow(() -> new AppException(ErrorCode.USER_EXISTED));

        userMapper.updateUser(user, request);

        var roles = roleRepository.findAllById(request.roles());
        user.setRoles(new HashSet<>(roles));

        return userMapper.toUserResponse(userRepository.save(user));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Override
    @CacheEvict(value = "users", allEntries = true)
    public void deleteUser(String id) {
        userRepository.deleteById(id);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Override
    @Cacheable(value = "users", key = "'list:' + #keyword + ':' + #departmentId + ':' + #roleName + ':' + #pageable.pageNumber + ':' + #pageable.pageSize")
    public PageResponse<UserResponse> getUsers(String keyword, String departmentId, String roleName, Pageable pageable) {
        var page = userRepository.searchUsers(keyword, departmentId, roleName, pageable).map(userMapper::toUserResponse);
        return PageResponse.from(page);
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Override
    @Cacheable(value = "user", key = "'detail:' + #id")
    public UserResponse getUser(String id) {
        return userMapper.toUserResponse(
                userRepository.findById(id).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED)));
    }

    @Override
    @CacheEvict(value = "user", allEntries = true)
    public void changePassword(String personalId, ChangePasswordRequest request) {
        User user = userRepository.findByPersonalId(personalId).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        if (!passwordEncoder.matches(request.oldPassword(), user.getPassword())) {
            throw new AppException(ErrorCode.INVALID_PASSWORD);
        }

        user.setPassword(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
    }

}
