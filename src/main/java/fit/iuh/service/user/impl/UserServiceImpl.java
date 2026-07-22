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
import fit.iuh.service.cache.RedisJsonCacheService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PostAuthorize;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.Duration;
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
    RedisJsonCacheService cacheService;

    @Override
    public UserResponse createUser(UserCreationRequest request) {
        if (userRepository.existsByPersonalId(request.personalId())) throw new AppException(ErrorCode.USER_EXISTED);

        User user = userMapper.toUser(request);
        user.setPassword(passwordEncoder.encode(request.password()));

        HashSet<Role> roles = new HashSet<>();
        roleRepository.findById(PredefinedRole.USER_ROLE).ifPresent(roles::add);

        user.setRoles(roles);
        cacheService.evictByPrefix("users:list:");
        cacheService.evictByPrefix("user:detail:");
        cacheService.evictByPrefix("user:me:");

        return userMapper.toUserResponse(userRepository.save(user));
    }

    @Override
    public UserResponse getMyInfo() {
        var context = SecurityContextHolder.getContext();
        String name = context.getAuthentication().getName();

        User user = userRepository.findByPersonalId(name).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        var userResponse = userMapper.toUserResponse(user);

        userResponse.setNoPassword(!StringUtils.hasText(user.getPassword()));
        String cacheKey = "user:me:" + name;
        cacheService.put(cacheKey, userResponse, Duration.ofMinutes(5));

        return userResponse;
    }

    @Override
    public void createPassword(PasswordCreationRequest request) {
        var context = SecurityContextHolder.getContext();
        String personalId = context.getAuthentication().getName();

        User user = userRepository.findByPersonalId(personalId).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        if (StringUtils.hasText(user.getPassword())) throw new AppException(ErrorCode.PASSWORD_EXISTED);

        user.setPassword(passwordEncoder.encode(request.password()));
        userRepository.save(user);
        cacheService.evictByPrefix("user:me:");
        cacheService.evictByPrefix("user:detail:");
    }

    @PostAuthorize("returnObject.personalId == authentication.name")
    @Override
    public UserResponse updateUser(String userId, UserUpdateRequest request) {
        User user = userRepository.findById(userId).orElseThrow(() -> new AppException(ErrorCode.USER_EXISTED));

        userMapper.updateUser(user, request);
        // user.setPassword(passwordEncoder.encode(request.getPassword()));

        var roles = roleRepository.findAllById(request.roles());
        user.setRoles(new HashSet<>(roles));
        cacheService.evictByPrefix("users:list:");
        cacheService.evictByPrefix("user:detail:");
        cacheService.evictByPrefix("user:me:");

        return userMapper.toUserResponse(userRepository.save(user));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Override
    public void deleteUser(String id) {
        userRepository.deleteById(id);
        cacheService.evictByPrefix("users:list:");
        cacheService.evictByPrefix("user:detail:");
        cacheService.evictByPrefix("user:me:");
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Override
    public PageResponse<UserResponse> getUsers(String keyword, String departmentId, String roleName, Pageable pageable) {
        String cacheKey = "users:list:" + String.valueOf(keyword) + ":" + String.valueOf(departmentId) + ":" + String.valueOf(roleName) + ":" + pageable.getPageNumber() + ":" + pageable.getPageSize();
        return cacheService.getPage(cacheKey, UserResponse.class)
                .orElseGet(() -> {
                    var page = userRepository.searchUsers(keyword, departmentId, roleName, pageable).map(userMapper::toUserResponse);
                    PageResponse<UserResponse> response = PageResponse.from(page);
                    cacheService.putPage(cacheKey, response, Duration.ofMinutes(10), UserResponse.class);
                    return response;
                });
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Override
    public UserResponse getUser(String id) {
        String cacheKey = "user:detail:" + id;
        return cacheService.get(cacheKey, UserResponse.class)
                .orElseGet(() -> {
                    UserResponse response = userMapper.toUserResponse(
                            userRepository.findById(id).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED)));
                    cacheService.put(cacheKey, response, Duration.ofMinutes(10));
                    return response;
                });
    }

    @Override
    public void changePassword(String personalId, ChangePasswordRequest request) {
        User user = userRepository.findByPersonalId(personalId).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        if (!passwordEncoder.matches(request.oldPassword(), user.getPassword())) {
            throw new AppException(ErrorCode.INVALID_PASSWORD);
        }

        user.setPassword(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        cacheService.evictByPrefix("user:detail:");
        cacheService.evictByPrefix("user:me:");
    }

}
