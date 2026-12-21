package fit.iuh.shared.service.user;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.repository.AdminAuditRepository;
import fit.iuh.shared.dto.request.user.UserUpdateRequest;
import fit.iuh.shared.entity.Department;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Mỗi khoa đúng 1 Quản trị viên khoa; gán / gỡ vai trò thì trưởng đơn vị đổi theo. */
class UnitAdminUniquenessTest {
    UserRepository users = mock(UserRepository.class);
    RoleRepository roles = mock(RoleRepository.class);
    DepartmentRepository departments = mock(DepartmentRepository.class);
    UserServiceImpl service =
            new UserServiceImpl(
                    users,
                    mock(UserMapper.class),
                    mock(PasswordEncoder.class),
                    roles,
                    mock(AdminAuditRepository.class),
                    departments);
    Department cntt = Department.builder().id("d1").build();
    User gv =
            User.builder()
                    .id("u1")
                    .personalId("gv01")
                    .department(cntt)
                    .roles(new HashSet<>(Set.of(Role.builder().name("GIANG_VIEN").build())))
                    .build();
    Role qtv = Role.builder().name("QUAN_TRI_VIEN_KHOA").build(),
            lecturer = Role.builder().name("GIANG_VIEN").build();

    @BeforeEach
    void login() {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new UsernamePasswordAuthenticationToken(
                                "admin", null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        when(users.findById("u1")).thenReturn(Optional.of(gv));
        when(users.save(any())).thenAnswer(i -> i.getArgument(0));
        when(roles.findAllById(any()))
                .thenAnswer(
                        i -> {
                            List<Role> out = new ArrayList<>();
                            for (Object n : (Iterable<?>) i.getArgument(0))
                                out.add("QUAN_TRI_VIEN_KHOA".equals(n) ? qtv : lecturer);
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

    @Test
    void secondUnitAdminInSameKhoaIsRejected() {
        when(users.unitAdminTakenByOther("d1", "gv01")).thenReturn(true);
        var error =
                assertThrows(
                        AppException.class,
                        () ->
                                service.updateUser(
                                        "u1", withRoles("QUAN_TRI_VIEN_KHOA", "GIANG_VIEN")));
        assertEquals(ErrorCode.UNIT_ADMIN_EXISTED, error.getErrorCode());
        assertNull(cntt.getHeadUserId());
    }

    @Test
    void assigningAndRemovingRoleMovesUnitHead() {
        service.updateUser("u1", withRoles("QUAN_TRI_VIEN_KHOA", "GIANG_VIEN"));
        assertEquals("u1", cntt.getHeadUserId());
        service.updateUser("u1", withRoles("GIANG_VIEN"));
        assertNull(cntt.getHeadUserId());
    }
}
