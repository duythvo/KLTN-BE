package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.repository.council.CouncilInnovationRepository;
import fit.iuh.innovation.service.innovation.support.InnovationAccess;
import fit.iuh.shared.entity.*;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.repository.user.UserRepository;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class InnovationAccessTest {
    final UserRepository users = mock(UserRepository.class);
    final CouncilInnovationRepository assignments = mock(CouncilInnovationRepository.class);
    final InnovationAccess service = new InnovationAccess(users, assignments);
    final Department own = Department.builder().id("own").build(),
            other = Department.builder().id("other").build();
    final User author = User.builder().id("author").department(own).roles(Set.of()).build();
    final Innovation idea = Innovation.builder().id("idea").user(author).build();

    void viewer(User user) {
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken("viewer", "x"));
        when(users.findByPersonalId("viewer")).thenReturn(Optional.of(user));
    }

    User user(String role, Department department) {
        return User.builder()
                .id("viewer")
                .department(department)
                .roles(Set.of(Role.builder().name(role).build()))
                .build();
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void roleAloneDoesNotGrantCouncilOrCrossFacultyAccess() {
        viewer(user("TV_HOI_DONG", own));
        assertThrows(AppException.class, () -> service.requireRead(idea));
        viewer(user("QUAN_TRI_VIEN_KHOA", other));
        assertThrows(AppException.class, () -> service.requireRead(idea));
        viewer(user("QUAN_TRI_VIEN_KHOA", own));
        assertDoesNotThrow(() -> service.requireRead(idea));
    }

    @Test
    void ownerLinkedCoauthorAndActuallyAssignedMemberCanRead() {
        viewer(author);
        assertDoesNotThrow(() -> service.requireRead(idea));
        var coauthor = user("GIANG_VIEN", other);
        viewer(coauthor);
        idea.setCoInnovation(Set.of(CoInnovation.builder().user(coauthor).build()));
        assertDoesNotThrow(() -> service.requireRead(idea));
        idea.setCoInnovation(Set.of());
        when(assignments.hasReader("idea", "viewer")).thenReturn(true);
        assertDoesNotThrow(() -> service.requireRead(idea));
    }
}
