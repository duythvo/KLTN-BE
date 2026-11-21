package fit.iuh.shared.service.user;

import fit.iuh.innovation.repository.AdminAuditRepository;
import fit.iuh.shared.dto.request.user.UserUpdateRequest;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.mapper.user.UserMapper;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.RoleRepository;
import fit.iuh.shared.repository.user.UserRepository;
import fit.iuh.shared.service.user.impl.UserServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDate;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class StaffFieldsUpdateTest {
    UserRepository users = mock(UserRepository.class);
    UserServiceImpl service = new UserServiceImpl(users, mock(UserMapper.class), mock(PasswordEncoder.class),
            mock(RoleRepository.class), mock(AdminAuditRepository.class), mock(DepartmentRepository.class));
    User gv = User.builder().id("u1").personalId("gv01").build();

    void login(String name, String... roles) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(name, null,
                java.util.Arrays.stream(roles).map(SimpleGrantedAuthority::new).toList()));
        when(users.findById("u1")).thenReturn(Optional.of(gv));
        when(users.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    @AfterEach
    void clear() { SecurityContextHolder.clearContext(); }

    @Test
    void userCannotMarkThemselvesPartyMember() {
        login("gv01");
        var request = new UserUpdateRequest(null, null, null, null, null, true, null, null, null);
        var error = assertThrows(AppException.class, () -> service.updateUser("u1", request));
        assertEquals(ErrorCode.UNAUTHORIZED, error.getErrorCode());
        assertFalse(gv.getIsPartyMember());
    }

    @Test
    void userCanStillEditOwnProfile() {
        login("gv01");
        assertDoesNotThrow(() -> service.updateUser("u1", new UserUpdateRequest("Tên mới", null, null, null, null, null, null, null, null)));
    }

    @Test
    void adminSetsStaffFieldsAndBlankPartyCellClearsIt() {
        login("admin", "ROLE_QUAN_TRI_VIEN_HE_THONG");
        gv.setPartyCellId("cell-1");
        service.updateUser("u1", new UserUpdateRequest(null, null, null, null, true, true, "", null, LocalDate.of(2015, 9, 1)));
        assertTrue(gv.getIsManager());
        assertTrue(gv.getIsPartyMember());
        assertNull(gv.getPartyCellId());
        assertEquals(LocalDate.of(2015, 9, 1), gv.getHireDate());
    }

    @Test
    void unchangedFieldsStayWhenNull() {
        login("admin", "ROLE_ADMIN");
        gv.setPartyCellId("cell-1");
        service.updateUser("u1", new UserUpdateRequest("x", null, null, null, null, null, null, null, null));
        assertEquals("cell-1", gv.getPartyCellId());
        verify(users).save(gv);
    }
}
