package fit.iuh.service;

import fit.iuh.dto.request.innovation.InnovationCreateRequest;
import fit.iuh.entity.Innovation;
import fit.iuh.entity.InnovationRound;
import fit.iuh.entity.InnovationPhase;
import fit.iuh.entity.User;
import fit.iuh.entity.enums.InnovationStatus;
import fit.iuh.entity.enums.InnovationRoundStatus;
import fit.iuh.entity.enums.PhaseTypeEnum;
import fit.iuh.exception.AppException;
import fit.iuh.exception.ErrorCode;
import fit.iuh.repository.AttachmentRepository;
import fit.iuh.repository.CoInnovationRepository;
import fit.iuh.repository.department.DepartmentRepository;
import fit.iuh.repository.form.FormDataRepository;
import fit.iuh.repository.innovation.InnovationRepository;
import fit.iuh.repository.innovation.InnovationRoundRepository;
import fit.iuh.repository.user.UserRepository;
import fit.iuh.service.innovation.impl.InnovationServiceImpl;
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
import java.util.Date;
import java.util.Set;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.ArgumentMatchers.any;

@ExtendWith(MockitoExtension.class)
class InnovationServiceTest {

    @Mock
    private InnovationRepository innovationRepository;

    @Mock
    private FormDataRepository formDataRepository;

    @Mock
    private AttachmentRepository attachmentRepository;

    @Mock
    private CoInnovationRepository coInnovationRepository;

    @Mock
    private InnovationRoundRepository innovationRoundRepository;

    @Mock
    private DepartmentRepository departmentRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private InnovationServiceImpl innovationService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("teacher", "password"));
    }

    @Test
    void createInnovation_shouldRejectInvalidAction() {
        User user = new User();
        user.setId("user-1");
        user.setPersonalId("teacher");
        when(userRepository.findByPersonalId("teacher")).thenReturn(Optional.of(user));

        InnovationCreateRequest request = new InnovationCreateRequest(
                "Sáng kiến A", "Mô tả", "APPROVE", false, null, List.of(), List.of(), List.of());

        AppException ex = assertThrows(AppException.class,
                () -> innovationService.createInnovation(request));
        assertEquals(ErrorCode.INVALID_KEY, ex.getErrorCode());
    }

    @Test
    void submitInnovation_shouldRejectWhenNotOwner() {
        User owner = new User();
        owner.setId("user-2");
        owner.setPersonalId("other-teacher");

        Innovation innovation = new Innovation();
        innovation.setId("inn-1");
        innovation.setCreatedBy("other-teacher");
        innovation.setStatus(InnovationStatus.DRAFT);

        User currentUser = new User();
        currentUser.setId("user-1");
        currentUser.setPersonalId("teacher");

        when(innovationRepository.findById("inn-1")).thenReturn(Optional.of(innovation));
        when(userRepository.findByPersonalId("teacher")).thenReturn(Optional.of(currentUser));

        AppException ex = assertThrows(AppException.class,
                () -> innovationService.submitInnovation("inn-1"));
        assertEquals(ErrorCode.UNAUTHORIZED, ex.getErrorCode());
        assertEquals(InnovationStatus.DRAFT, innovation.getStatus());
    }

    @Test
    void submitInnovation_shouldRejectWhenNotInDraftStatus() {
        User currentUser = new User();
        currentUser.setId("user-1");
        currentUser.setPersonalId("teacher");

        Innovation innovation = new Innovation();
        innovation.setId("inn-1");
        innovation.setCreatedBy("teacher");
        innovation.setStatus(InnovationStatus.SUBMITTED);

        when(innovationRepository.findById("inn-1")).thenReturn(Optional.of(innovation));
        when(userRepository.findByPersonalId("teacher")).thenReturn(Optional.of(currentUser));

        AppException ex = assertThrows(AppException.class,
                () -> innovationService.submitInnovation("inn-1"));
        assertEquals(ErrorCode.INVALID_KEY, ex.getErrorCode());
    }

    private void prepareExpiredSubmissionWindow() {
        User user = new User();
        user.setPersonalId("teacher");
        when(userRepository.findByPersonalId("teacher")).thenReturn(Optional.of(user));
        LocalDate today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
        InnovationPhase phase = new InnovationPhase();
        phase.setPhaseType(PhaseTypeEnum.SUBMISSION);
        phase.setStartDate(asDate(today.minusDays(10)));
        phase.setEndDate(asDate(today.minusDays(1)));
        phase.setDeadline(true);
        InnovationRound round = new InnovationRound();
        round.setInnovationRoundStatus(InnovationRoundStatus.OPEN);
        round.setStartDate(asDate(today.minusDays(10)));
        round.setEndDate(asDate(today.plusDays(10)));
        round.setInnovationPhases(Set.of(phase));
        when(innovationRoundRepository.findAll()).thenReturn(List.of(round));
    }

    private Date asDate(LocalDate day) {
        return Date.from(day.atStartOfDay(ZoneOffset.UTC).toInstant());
    }

    private Innovation draft() {
        Innovation draft = new Innovation();
        draft.setCreatedBy("teacher");
        draft.setStatus(InnovationStatus.DRAFT);
        when(innovationRepository.findById("inn-1")).thenReturn(Optional.of(draft));
        return draft;
    }

    @Test void createWithSubmitCannotBypassDeadline() {
        prepareExpiredSubmissionWindow();
        var request = new InnovationCreateRequest("Sáng kiến", "", "SUBMIT", false, null, List.of(), List.of(), List.of());
        assertEquals(ErrorCode.SUBMISSION_WINDOW_CLOSED, assertThrows(AppException.class,
                () -> innovationService.createInnovation(request)).getErrorCode());
        verify(innovationRepository, never()).save(any());
    }

    @Test void updateWithSubmitCannotBypassDeadline() {
        prepareExpiredSubmissionWindow();
        Innovation draft = draft();
        var request = new InnovationCreateRequest("Sáng kiến", "", "SUBMIT", false, null, List.of(), List.of(), List.of());
        assertEquals(ErrorCode.SUBMISSION_WINDOW_CLOSED, assertThrows(AppException.class,
                () -> innovationService.updateInnovation("inn-1", request)).getErrorCode());
        assertEquals(InnovationStatus.DRAFT, draft.getStatus());
        verify(innovationRepository, never()).save(any());
    }

    @Test void submitDraftCannotBypassDeadline() {
        prepareExpiredSubmissionWindow();
        Innovation draft = draft();
        assertEquals(ErrorCode.SUBMISSION_WINDOW_CLOSED, assertThrows(AppException.class,
                () -> innovationService.submitInnovation("inn-1")).getErrorCode());
        assertEquals(InnovationStatus.DRAFT, draft.getStatus());
    }
}
