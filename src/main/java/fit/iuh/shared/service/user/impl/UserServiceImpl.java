package fit.iuh.shared.service.user.impl;

import fit.iuh.innovation.entity.AdminAuditEvent;
import fit.iuh.innovation.repository.AdminAuditRepository;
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
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.RoleRepository;
import fit.iuh.shared.repository.user.UserRepository;
import java.util.HashSet;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/** Cài đặt {@link UserService}. */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class UserServiceImpl implements fit.iuh.shared.service.user.UserService {
    UserRepository userRepository;
    UserMapper userMapper;
    PasswordEncoder passwordEncoder;
    private final RoleRepository roleRepository;
    AdminAuditRepository audit;
    DepartmentRepository departments;

    @Override
    @PreAuthorize("hasAnyRole('ADMIN')")
    @Transactional
    @Caching(
            evict = {
                @CacheEvict(value = "users", allEntries = true),
                @CacheEvict(
                        value = "departments",
                        allEntries = true) // trưởng đơn vị đổi theo vai trò QTV khoa
            },
            put = {@CachePut(value = "user", key = "'detail:' + #result.id")})
    public UserResponse createUser(UserCreationRequest request) {
        if (request.roles() != null && request.roles().contains(PredefinedRole.ADMIN_ROLE))
            throw adminRoleNotGrantable();
        if (userRepository.existsByPersonalId(request.personalId())
                || (StringUtils.hasText(request.email())
                        && userRepository.existsByEmail(request.email()))) {
            throw new AppException(ErrorCode.USER_EXISTED);
        }

        User user = userMapper.toUser(request);
        user.setPassword(passwordEncoder.encode(request.password()));

        HashSet<Role> roles = new HashSet<>();
        var names =
                request.roles() == null
                        ? java.util.List.of(PredefinedRole.GIANG_VIEN)
                        : request.roles();
        roles.addAll(roleRepository.findAllById(names));
        if (roles.isEmpty() || roles.size() != new HashSet<>(names).size())
            throw new AppException(ErrorCode.ADMIN_INVALID_ROLE);
        if (StringUtils.hasText(request.departmentId()))
            user.setDepartment(
                    departments
                            .findById(request.departmentId())
                            .orElseThrow(() -> new AppException(ErrorCode.DEPARTMENT_NOT_EXISTED)));

        user.setRoles(roles);

        var saved = userRepository.save(user);
        syncUnitAdmin(saved, false);
        audit.save(
                new AdminAuditEvent(
                        SecurityContextHolder.getContext().getAuthentication().getName(),
                        "ACCOUNT_CREATED",
                        saved.getId()));
        return userMapper.toUserResponse(saved);
    }

    @Override
    @Cacheable(
            value = "user",
            key =
                    "'me:' + T(org.springframework.security.core.context.SecurityContextHolder).getContext().getAuthentication().getName()")
    public UserResponse getMyInfo() {
        var context = SecurityContextHolder.getContext();
        String name = context.getAuthentication().getName();

        User user =
                userRepository
                        .findByPersonalId(name)
                        .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        var userResponse = userMapper.toUserResponse(user);

        userResponse.setNoPassword(!StringUtils.hasText(user.getPassword()));

        return userResponse;
    }

    @Override
    @CacheEvict(value = "user", allEntries = true)
    public void createPassword(PasswordCreationRequest request) {
        var context = SecurityContextHolder.getContext();
        String personalId = context.getAuthentication().getName();

        User user =
                userRepository
                        .findByPersonalId(personalId)
                        .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        if (StringUtils.hasText(user.getPassword()))
            throw new AppException(ErrorCode.PASSWORD_EXISTED);

        user.setPassword(passwordEncoder.encode(request.password()));
        userRepository.save(user);
    }

    @Override
    @Transactional
    @Caching(
            evict = {
                @CacheEvict(value = "users", allEntries = true),
                @CacheEvict(value = "user", key = "'me:' + #result.personalId")
            })
    public UserResponse updateMySignature(String signatureUrl) {
        var context = SecurityContextHolder.getContext();
        String personalId = context.getAuthentication().getName();
        User user =
                userRepository
                        .findByPersonalId(personalId)
                        .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        fit.iuh.shared.util.SignatureImages.requireValid(signatureUrl);
        user.setSignatureUrl(signatureUrl == null || signatureUrl.isBlank() ? null : signatureUrl);
        User saved = userRepository.save(user);
        return userMapper.toUserResponse(saved);
    }

    @Override
    @Caching(
            evict = {
                @CacheEvict(value = "users", allEntries = true),
                @CacheEvict(value = "departments", allEntries = true),
                @CacheEvict(value = "user", key = "'me:' + #result.personalId")
            },
            put = {@CachePut(value = "user", key = "'detail:' + #userId")})
    @Transactional
    public UserResponse updateUser(String userId, UserUpdateRequest request) {
        User user =
                userRepository
                        .findById(userId)
                        .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        var auth = SecurityContextHolder.getContext().getAuthentication();
        boolean admin =
                auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        if (!admin && (!user.getPersonalId().equals(auth.getName()) || request.roles() != null)) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }

        if (request.roles() != null) {
            var names = new HashSet<>(request.roles());
            if (names.isEmpty()) throw new AppException(ErrorCode.ADMIN_INVALID_ROLE);
            var roles = roleRepository.findAllById(request.roles());
            if (roles.size() != names.size()) throw new AppException(ErrorCode.ADMIN_INVALID_ROLE);
            var currentNames =
                    user.getRoles().stream()
                            .map(Role::getName)
                            .collect(java.util.stream.Collectors.toSet());
            // vai trò ADMIN không cấp / gỡ qua giao diện:
            // chỉ giữ nguyên trạng thái hiện có của tài khoản
            if (names.contains(PredefinedRole.ADMIN_ROLE)
                    != currentNames.contains(PredefinedRole.ADMIN_ROLE))
                throw adminRoleNotGrantable();
            if (user.getPersonalId().equals(auth.getName()) && !currentNames.equals(names)) {
                throw new AppException(ErrorCode.ADMIN_SELF_MODIFICATION);
            }
            user.setRoles(new HashSet<>(roles));
            if (!currentNames.equals(names)) user.setTokenVersion(user.getTokenVersion() + 1);
            syncUnitAdmin(user, currentNames.contains(PredefinedRole.QUAN_TRI_VIEN_KHOA));
        }
        userMapper.updateUser(user, request);

        var saved = userRepository.save(user);
        audit.save(
                new AdminAuditEvent(
                        auth.getName(),
                        request.roles() == null ? "ACCOUNT_UPDATED" : "ACCOUNT_ROLES_UPDATED",
                        userId));
        return userMapper.toUserResponse(saved);
    }

    private static AppException adminRoleNotGrantable() {
        return new AppException(
                ErrorCode.ADMIN_INVALID_ROLE,
                "Không được cấp hoặc gỡ vai trò Quản trị viên hệ thống (ADMIN).");
    }

    /**
     * Mỗi khoa đúng 1 Quản trị viên khoa và người đó là trưởng đơn vị (departments.head_user_id —
     * người ký / duyệt của khoa). Gán vai trò → đặt trưởng đơn vị; gỡ vai trò → bỏ trưởng đơn vị
     * nếu đang là người này.
     */
    private void syncUnitAdmin(User user, boolean wasUnitAdmin) {
        boolean isUnitAdmin =
                user.getRoles().stream()
                        .anyMatch(r -> PredefinedRole.QUAN_TRI_VIEN_KHOA.equals(r.getName()));
        var dept = user.getDepartment();
        if (isUnitAdmin) {
            if (dept == null) throw new AppException(ErrorCode.UNIT_ADMIN_NEEDS_DEPARTMENT);
            if (userRepository.unitAdminTakenByOther(dept.getId(), user.getPersonalId()))
                throw new AppException(ErrorCode.UNIT_ADMIN_EXISTED);
            dept.setHeadUserId(user.getId());
            departments.save(dept);
        } else if (wasUnitAdmin && dept != null && user.getId().equals(dept.getHeadUserId())) {
            dept.setHeadUserId(null);
            departments.save(dept);
        }
    }

    @PreAuthorize("hasAnyRole('ADMIN')")
    @Override
    @Caching(
            evict = {
                @CacheEvict(value = "users", allEntries = true),
                @CacheEvict(value = "user", key = "'detail:' + #id")
            })
    @Transactional
    public void deleteUser(String id) {
        User user =
                userRepository
                        .findById(id)
                        .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
        if (user.getPersonalId()
                .equals(SecurityContextHolder.getContext().getAuthentication().getName())) {
            throw new AppException(ErrorCode.ADMIN_SELF_MODIFICATION);
        }
        // Giữ liên kết hồ sơ nghiên cứu và chữ ký với tài khoản.
        user.setDisabled(true);
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
        audit.save(
                new AdminAuditEvent(
                        SecurityContextHolder.getContext().getAuthentication().getName(),
                        "ACCOUNT_DISABLED",
                        id));
    }

    // Danh sách nhân sự chỉ cho vai trò quản lý / hội đồng
    // (dùng ở picker thành viên); tài khoản thường không xem được.
    @PreAuthorize("hasAnyRole('ADMIN','QUAN_TRI_VIEN_KHOA'," + "'QUAN_TRI_VIEN_QLKH_HTQT')")
    @Override
    @Transactional(
            readOnly = true) // mapper đọc roles (lazy) — open-in-view tắt nên phải có session
    @Cacheable(
            value = "users",
            key =
                    "'list:' + (#keyword != null ? #keyword : '') + ':' + (#departmentId != null ? #departmentId : '') + ':' + (#roleName != null ? #roleName : '') + ':' + #pageable.pageNumber + ':' + #pageable.pageSize")
    public PageResponse<UserResponse> getUsers(
            String keyword, String departmentId, String roleName, Pageable pageable) {
        var page =
                userRepository
                        .searchUsers(keyword, departmentId, roleName, pageable)
                        .map(userMapper::toUserResponse);
        return PageResponse.from(page);
    }

    @PreAuthorize("isAuthenticated()")
    @Override
    @Transactional(readOnly = true) // findById không nạp sẵn roles
    @Cacheable(value = "user", key = "'detail:' + #id")
    public UserResponse getUser(String id) {
        return userMapper.toUserResponse(
                userRepository
                        .findById(id)
                        .or(() -> userRepository.findByPersonalId(id))
                        .orElseThrow(
                                () ->
                                        new AppException(
                                                ErrorCode.USER_NOT_EXISTED,
                                                "Mã nhân sự ["
                                                        + id
                                                        + "] không tồn tại trong hệ thống IUH")));
    }

    @Override
    @CacheEvict(value = "user", allEntries = true)
    public void changePassword(String identifier, ChangePasswordRequest request) {
        User user =
                userRepository
                        .findByPersonalId(identifier)
                        .or(() -> userRepository.findById(identifier))
                        .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        if (!user.getPersonalId()
                .equals(SecurityContextHolder.getContext().getAuthentication().getName())) {
            throw new AppException(ErrorCode.UNAUTHORIZED);
        }

        if (!passwordEncoder.matches(request.oldPassword(), user.getPassword())) {
            throw new AppException(ErrorCode.OLD_PASSWORD_INCORRECT);
        }

        if (passwordEncoder.matches(request.newPassword(), user.getPassword())) {
            throw new AppException(ErrorCode.PASSWORD_SAME_AS_OLD);
        }

        user.setPassword(passwordEncoder.encode(request.newPassword()));
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
    }
}
