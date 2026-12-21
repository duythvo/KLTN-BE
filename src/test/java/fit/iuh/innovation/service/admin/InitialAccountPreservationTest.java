package fit.iuh.innovation.service.admin;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.entity.*;
import fit.iuh.shared.entity.*;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.*;
import fit.iuh.shared.runner.AdminUserInitializer;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

class InitialAccountPreservationTest {
    @Test
    void restartDoesNotUndoPasswordRoleOrLockChanges() {
        var users = mock(UserRepository.class);
        var initial = Role.builder().name("ADMIN").build();
        var assigned = Role.builder().name("USER").build();
        var existing =
                User.builder()
                        .personalId("admin")
                        .password("changed-hash")
                        .roles(Set.of(assigned))
                        .disabled(true)
                        .tokenVersion(12)
                        .build();
        when(users.findByPersonalId("admin")).thenReturn(Optional.of(existing));
        var initializer =
                new AdminUserInitializer(
                        users, mock(RoleRepository.class), mock(DepartmentRepository.class));
        ReflectionTestUtils.invokeMethod(
                initializer,
                "createOrUpdateUser",
                "admin",
                "default-password",
                "Admin",
                "admin@example.invalid",
                "",
                null,
                Set.of(initial),
                mock(PasswordEncoder.class));
        assertEquals("changed-hash", existing.getPassword());
        assertEquals(Set.of(assigned), existing.getRoles());
        assertTrue(existing.isDisabled());
        assertEquals(12, existing.getTokenVersion());
        verify(users, never()).saveAndFlush(any());
    }
}
