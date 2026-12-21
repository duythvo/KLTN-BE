package fit.iuh.shared.service.user;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.repository.AdminAuditRepository;
import fit.iuh.shared.dto.request.user.UserCreationRequest;
import fit.iuh.shared.dto.request.user.UserUpdateRequest;
import fit.iuh.shared.entity.Role;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.mapper.user.UserMapper;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.RoleRepository;
import fit.iuh.shared.repository.user.UserRepository;
import fit.iuh.shared.service.user.impl.UserServiceImpl;
import java.util.*;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

/** ADMIN cấp được mọi vai trò khác, nhưng không cấp (hay gỡ) vai trò ADMIN. */
class AdminRoleNotGrantableTest {
    UserRepository users = mock(UserRepository.class);
    RoleRepository roles = mock(RoleRepository.class);
    UserServiceImpl service =
            new UserServiceImpl(
                    users,
                    mock(UserMapper.class),
                    mock(PasswordEncoder.class),
                    roles,
                    mock(AdminAuditRepository.class),
                    mock(DepartmentRepository.class));
    User gv =
            User.builder()
                    .id("u1")
                    .personalId("gv01")
                    .roles(new HashSet<>(Set.of(Role.builder().name("GIANG_VIEN").build())))
                    .build();
    User otherAdmin =
            User.builder()
                    .id("u2")
                    .personalId("admin2")
                    .roles(new HashSet<>(Set.of(Role.builder().name("ADMIN").build())))
                    .build();

    @BeforeEach
    void login() {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new UsernamePasswordAuthenticationToken(
                                "admin", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        when(users.findById("u1")).thenReturn(Optional.of(gv));
        when(users.findById("u2")).thenReturn(Optional.of(otherAdmin));
        when(users.save(any())).thenAnswer(i -> i.getArgument(0));
        when(roles.findAllById(any()))
                .thenAnswer(
                        i -> {
                            List<Role> out = new ArrayList<>();
                            for (Object n : (Iterable<?>) i.getArgument(0))
                                out.add(Role.builder().name((String) n).build());
                            return out;
                        });
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    UserUpdateRequest withRoles(String... names) {
        return new UserUpdateRequest(null, null, null, List.of(names));
    }

    static Set<String> names(User u) {
        return u.getRoles().stream().map(Role::getName).collect(Collectors.toSet());
    }

    @Test
    void otherRolesCanBeGranted() {
        service.updateUser("u1", withRoles("GIANG_VIEN", "THU_KY", "ADMIN_TCHC"));
        assertEquals(Set.of("GIANG_VIEN", "THU_KY", "ADMIN_TCHC"), names(gv));
    }

    @Test
    void adminRoleCannotBeGranted() {
        var e =
                assertThrows(
                        AppException.class,
                        () -> service.updateUser("u1", withRoles("GIANG_VIEN", "ADMIN")));
        assertEquals(ErrorCode.ADMIN_INVALID_ROLE, e.getErrorCode());
        assertEquals(Set.of("GIANG_VIEN"), names(gv));
    }

    @Test
    void adminRoleCannotBeRemovedEither() {
        assertThrows(AppException.class, () -> service.updateUser("u2", withRoles("GIANG_VIEN")));
        assertEquals(Set.of("ADMIN"), names(otherAdmin));
    }

    @Test
    void existingAdminKeepsAdminWhileOtherRolesChange() {
        service.updateUser("u2", withRoles("ADMIN", "THU_KY"));
        assertEquals(Set.of("ADMIN", "THU_KY"), names(otherAdmin));
    }

    @Test
    void newAccountCannotBeAdmin() {
        var e =
                assertThrows(
                        AppException.class,
                        () ->
                                service.createUser(
                                        new UserCreationRequest(
                                                "x1",
                                                "Abcdef1!",
                                                null,
                                                "X",
                                                null,
                                                List.of("ADMIN"),
                                                null)));
        assertEquals(ErrorCode.ADMIN_INVALID_ROLE, e.getErrorCode());
        verify(users, never()).save(any());
    }
}
