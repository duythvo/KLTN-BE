package fit.iuh.shared.service.user.impl;

import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.shared.dto.request.auth.ChangePasswordRequest;
import fit.iuh.shared.dto.request.auth.PasswordCreationRequest;
import fit.iuh.shared.dto.request.user.UserCreationRequest;
import fit.iuh.shared.dto.request.user.UserUpdateRequest;
import fit.iuh.shared.dto.response.PageResponse;
import fit.iuh.shared.dto.response.auth.UserResponse;
import fit.iuh.shared.entity.Role;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.mapper.user.UserMapper;
import fit.iuh.shared.repository.user.RoleRepository;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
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
public class UserServiceImpl implements fit.iuh.shared.service.user.UserService {
    UserRepository userRepository;
    UserMapper userMapper;
    PasswordEncoder passwordEncoder;
    private final RoleRepository roleRepository;

    @Override
    @Caching(
            evict = {
                    @CacheEvict(value = "users", allEntries = true)
            },
            put = {
                    @CachePut(value = "user", key = "'detail:' + #result.id")
            }
    )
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

    @PostAuthorize("returnObject.personalId == authentication.name or hasAnyRole('ADMIN', 'QUAN_TRI_VIEN_HE_THONG')")
    @Override
    @Caching(
            evict = {
                    @CacheEvict(value = "users", allEntries = true),
                    @CacheEvict(value = "user", key = "'me:' + #result.personalId")
            },
            put = {
                    @CachePut(value = "user", key = "'detail:' + #userId")
            }
    )
    public UserResponse updateUser(String userId, UserUpdateRequest request) {
        User user = userRepository.findById(userId).orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        userMapper.updateUser(user, request);

        if (request.roles() != null) {
            var roles = roleRepository.findAllById(request.roles());
            user.setRoles(new HashSet<>(roles));
        }

        return userMapper.toUserResponse(userRepository.save(user));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Override
    @Caching(evict = {
            @CacheEvict(value = "users", allEntries = true),
            @CacheEvict(value = "user", key = "'detail:' + #id")
    })
    public void deleteUser(String id) {
        userRepository.deleteById(id);
    }

    @PreAuthorize("isAuthenticated()")
    @Override
    @Cacheable(value = "users", key = "'list:' + (#keyword != null ? #keyword : '') + ':' + (#departmentId != null ? #departmentId : '') + ':' + (#roleName != null ? #roleName : '') + ':' + #pageable.pageNumber + ':' + #pageable.pageSize")
    public PageResponse<UserResponse> getUsers(String keyword, String departmentId, String roleName, Pageable pageable) {
        var page = userRepository.searchUsers(keyword, departmentId, roleName, pageable).map(userMapper::toUserResponse);
        return PageResponse.from(page);
    }

    @PreAuthorize("isAuthenticated()")
    @Override
    @Cacheable(value = "user", key = "'detail:' + #id")
    public UserResponse getUser(String id) {
        return userMapper.toUserResponse(
                userRepository.findById(id)
                        .or(() -> userRepository.findByPersonalId(id))
                        .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED, "Mã nhân sự [" + id + "] không tồn tại trong hệ thống IUH")));
    }

    @Override
    @CacheEvict(value = "user", allEntries = true)
    public void changePassword(String identifier, ChangePasswordRequest request) {
        User user = userRepository.findByPersonalId(identifier)
                .or(() -> userRepository.findById(identifier))
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        if (!passwordEncoder.matches(request.oldPassword(), user.getPassword())) {
            throw new AppException(ErrorCode.OLD_PASSWORD_INCORRECT);
        }

        if (passwordEncoder.matches(request.newPassword(), user.getPassword())) {
            throw new AppException(ErrorCode.PASSWORD_SAME_AS_OLD);
        }

        user.setPassword(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
    }
}
