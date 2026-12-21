package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.repository.council.CouncilInnovationRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.innovation.impl.FacultyDecisionServiceImpl;
import fit.iuh.innovation.service.innovation.support.UnassignedInnovationGuard;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.Role;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.repository.user.UserRepository;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 2026-12-15: Khoa duyệt thẳng bài không chấm điểm; không kết thúc Chấm Khoa khi còn bài chưa xếp
 * hội đồng.
 */
class NonScoredAndUnassignedTest {
    private final InnovationRepository innovations = mock(InnovationRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final CouncilInnovationRepository assignments = mock(CouncilInnovationRepository.class);
    private final Department cntt = Department.builder().id("cntt").build(),
            ck = Department.builder().id("ck").build();
    private final InnovationRound round =
            InnovationRound.builder()
                    .id("r")
                    .innovationRoundStatus(InnovationRoundStatus.ACTIVE)
                    .build();

    private Innovation idea(String id, boolean score, InnovationStatus status, Department d) {
        return Innovation.builder()
                .id(id)
                .innovationName("SK " + id)
                .isScore(score)
                .status(status)
                .innovationRound(round)
                .user(User.builder().id("u" + id).department(d).build())
                .build();
    }

    @BeforeEach
    void login() {
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken("tk", null, List.of()));
        when(users.findByPersonalId("tk"))
                .thenReturn(
                        Optional.of(
                                User.builder()
                                        .id("tk")
                                        .fullName("Trưởng khoa")
                                        .department(cntt)
                                        .roles(
                                                Set.of(
                                                        Role.builder()
                                                                .name("QUAN_TRI_VIEN_KHOA")
                                                                .build()))
                                        .build()));
    }

    @AfterEach
    void logout() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void facultyApprovesOrRejectsOnlyItsOwnNonScoredSubmissions() {
        var service = new FacultyDecisionServiceImpl(innovations, users);
        var a = idea("a", false, InnovationStatus.SUBMITTED, cntt);
        when(innovations.findAllById(any())).thenReturn(List.of(a));
        service.decide(List.of("a"), true);
        assertEquals(InnovationStatus.KHOA_APPROVED, a.getStatus());
        assertEquals("Trưởng khoa", a.getKhoaDecidedBy());
        assertNotNull(a.getKhoaDecidedAt());

        for (var bad :
                List.of(
                        idea("s", true, InnovationStatus.SUBMITTED, cntt),
                        idea("o", false, InnovationStatus.SUBMITTED, ck),
                        idea("d", false, InnovationStatus.DRAFT, cntt))) {
            when(innovations.findAllById(any())).thenReturn(List.of(bad));
            assertThrows(
                    AppException.class,
                    () -> service.decide(List.of(bad.getId()), true),
                    bad.getId());
        }
    }

    @Test
    void scoredSubmissionsWithoutAFacultyCouncilBlockClosing() {
        var guard = new UnassignedInnovationGuard(innovations, assignments);
        var waiting = idea("w", true, InnovationStatus.SUBMITTED, cntt);
        var placed = idea("p", true, InnovationStatus.PENDING_KHOA_REVIEW, cntt);
        var tracking = idea("t", false, InnovationStatus.SUBMITTED, cntt);
        var otherFaculty = idea("x", true, InnovationStatus.SUBMITTED, ck);
        when(innovations.findIdsByRoundId("r")).thenReturn(List.of("w", "p", "t", "x"));
        when(innovations.findAllById(any()))
                .thenReturn(List.of(waiting, placed, tracking, otherFaculty));
        when(assignments.existsElsewhere(eq("p"), eq(ReviewCouncilLevelEnum.KHOA), eq("r"), eq("")))
                .thenReturn(true);

        assertEquals(List.of(waiting), guard.unassigned("r", "cntt"));
        assertEquals(2, guard.unassigned("r", null).size());
        assertThrows(AppException.class, () -> guard.requireNone("r", "cntt"));
    }
}
