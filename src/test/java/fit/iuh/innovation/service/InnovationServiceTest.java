package fit.iuh.innovation.service;

import fit.iuh.innovation.service.innovation.impl.InnovationServiceImpl;
import fit.iuh.shared.entity.Department;
import fit.iuh.innovation.dto.request.innovation.InnovationCreateRequest;
import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.InnovationPhase;
import fit.iuh.shared.entity.User;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.innovation.repository.AttachmentRepository;
import fit.iuh.innovation.repository.CoInnovationRepository;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.innovation.repository.form.FormDataRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.shared.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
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
    private InnovationRound boundRound;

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
        boundRound = InnovationRoundTestFixtures.scoring(fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.KHOA);
    }

    private Date asDate(LocalDate day) {
        return Date.from(day.atStartOfDay(ZoneOffset.UTC).toInstant());
    }

    private Innovation draft() {
        Innovation draft = new Innovation();
        draft.setCreatedBy("teacher");
        draft.setStatus(InnovationStatus.DRAFT);
        draft.setInnovationRound(boundRound);
        when(innovationRepository.findById("inn-1")).thenReturn(Optional.of(draft));
        return draft;
    }

    @Test void createWithSubmitCannotBypassDeadline() {
        prepareExpiredSubmissionWindow();
        when(innovationRoundRepository.findById("round-1")).thenReturn(Optional.of(boundRound));
        var request = new InnovationCreateRequest("Sáng kiến", "", "SUBMIT", false, null, List.of(), List.of(), List.of(), "round-1");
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

    private void login() {
        when(userRepository.findByPersonalId("teacher")).thenReturn(Optional.of(User.builder().personalId("teacher").build()));
    }
    private InnovationCreateRequest request(String roundId, String action) {
        return new InnovationCreateRequest("Sáng kiến", "", action, true, null, List.of(), List.of(), List.of(), roundId);
    }
    @Test void creationRequiresExplicitRoundEvenForDraft() {
        login();
        for (String action : List.of("DRAFT", "SUBMIT")) {
            assertEquals(ErrorCode.INNOVATION_ROUND_REQUIRED, assertThrows(AppException.class,
                    () -> innovationService.createInnovation(request(null, action))).getErrorCode());
        }
        verify(innovationRepository, never()).save(any());
        verify(innovationRoundRepository, never()).findAll();
    }
    @Test void creationRejectsUnknownRound() {
        login();
        when(innovationRoundRepository.findById("missing")).thenReturn(Optional.empty());
        assertEquals(ErrorCode.INNOVATION_ROUND_NOT_FOUND, assertThrows(AppException.class,
                () -> innovationService.createInnovation(request("missing", "DRAFT"))).getErrorCode());
        verify(innovationRepository, never()).save(any());
    }
    @ParameterizedTest @EnumSource(value = InnovationRoundStatus.class, names = {"DRAFT", "CANCELLED", "COMPLETED", "INACTIVE"})
    void creationRejectsClosedOrUnpublishedRound(InnovationRoundStatus status) {
        login();
        var round = InnovationRoundTestFixtures.accepting();
        round.setInnovationRoundStatus(status);
        when(innovationRoundRepository.findById("round-1")).thenReturn(Optional.of(round));
        assertEquals(ErrorCode.SUBMISSION_WINDOW_CLOSED, assertThrows(AppException.class,
                () -> innovationService.createInnovation(request("round-1", "DRAFT"))).getErrorCode());
        verify(innovationRepository, never()).save(any());
    }
    @Test void boundDraftCannotSwitchToAnotherRound() {
        login();
        boundRound = InnovationRoundTestFixtures.accepting();
        var draft = draft();
        assertEquals(ErrorCode.INVALID_INNOVATION_ROUND, assertThrows(AppException.class,
                () -> innovationService.updateInnovation("inn-1", request("another-round", "SUBMIT"))).getErrorCode());
        assertEquals(boundRound, draft.getInnovationRound());
        verify(innovationRepository, never()).save(any());
    }
    @Test void legacyUnboundDraftCannotImplicitlyChooseAnOpenRound() {
        login();
        draft();
        assertEquals(ErrorCode.INNOVATION_ROUND_REQUIRED, assertThrows(AppException.class,
                () -> innovationService.submitInnovation("inn-1")).getErrorCode());
        verify(innovationRoundRepository, never()).findAll();
    }
    @Test void activeRoundLookupRejectsAmbiguousSelection() {
        when(innovationRoundRepository.findAll()).thenReturn(List.of(InnovationRoundTestFixtures.accepting(), InnovationRoundTestFixtures.accepting()));
        assertEquals(ErrorCode.INNOVATION_ROUND_AMBIGUOUS, assertThrows(AppException.class,
                () -> innovationService.checkInnovationRound()).getErrorCode());
    }
    @Test void activeRoundLookupRejectsScoringRound() {
        when(innovationRoundRepository.findAll()).thenReturn(List.of(InnovationRoundTestFixtures.scoring(fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.KHOA)));
        assertEquals(ErrorCode.SUBMISSION_WINDOW_CLOSED, assertThrows(AppException.class,
                () -> innovationService.checkInnovationRound()).getErrorCode());
    }
}
