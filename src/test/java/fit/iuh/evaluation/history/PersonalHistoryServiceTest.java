package fit.iuh.evaluation.history;

import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PersonalHistoryServiceTest {
    @Mock PersonalHistoryRepository records;
    @Mock UserRepository users;
    @InjectMocks PersonalHistoryService service;

    @BeforeEach
    void signIn() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("gv1", "x"));
        lenient().when(users.findByPersonalId("gv1")).thenReturn(Optional.of(User.builder().id("u1").personalId("gv1").build()));
    }

    @Test
    void academicYearMustBeConsecutiveYears() {
        assertEquals("2024-2025", PersonalHistoryService.year(" 2024-2025 "));
        assertThrows(AppException.class, () -> PersonalHistoryService.year("2024-2026"));
        assertThrows(AppException.class, () -> PersonalHistoryService.year("2024"));
    }

    @Test
    void importSkipsRowsAlreadyThereAndNamesTheBadLine() {
        when(records.findByUserIdOrderByAcademicYearDescCreatedAtAsc("u1")).thenReturn(List.of(PersonalHistoryRecord.builder()
                .userId("u1").kind(PersonalHistoryRecord.Kind.TITLE).academicYear("2023-2024").content("Lao động tiên tiến").build()));
        service.importRows(List.of(
                new PersonalHistoryService.Item(null, PersonalHistoryRecord.Kind.TITLE, "2023-2024", "lao động tiên tiến", null),
                new PersonalHistoryService.Item(null, PersonalHistoryRecord.Kind.AWARD, "2023-2024", "Giấy khen Hiệu trưởng", "123/QĐ")));
        verify(records, times(1)).save(any());

        AppException bad = assertThrows(AppException.class, () -> service.importRows(List.of(
                new PersonalHistoryService.Item(null, PersonalHistoryRecord.Kind.RATING, "2023", "Tốt", null))));
        assertTrue(bad.getMessage().startsWith("Dòng 2"), bad.getMessage());
    }

    @Test
    void cannotDeleteSomeoneElsesRow() {
        when(records.findById("r1")).thenReturn(Optional.of(PersonalHistoryRecord.builder().id("r1").userId("other").build()));
        assertThrows(AppException.class, () -> service.delete("r1"));
        verify(records, never()).delete(any());
    }
}
