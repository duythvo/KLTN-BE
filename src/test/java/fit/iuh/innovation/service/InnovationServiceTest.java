package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import fit.iuh.innovation.dto.request.innovation.InnovationCreateRequest;
import fit.iuh.innovation.entity.Innovation;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.repository.AttachmentRepository;
import fit.iuh.innovation.repository.CoInnovationRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.innovation.service.innovation.impl.InnovationServiceImpl;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

@ExtendWith(MockitoExtension.class)
class InnovationServiceTest {
    private InnovationRound boundRound;

    @Mock private InnovationRepository innovationRepository;

    @Mock private AttachmentRepository attachmentRepository;

    @Mock private CoInnovationRepository coInnovationRepository;

    @Mock private InnovationRoundRepository innovationRoundRepository;

    @Mock private DepartmentRepository departmentRepository;

    @Mock private UserRepository userRepository;

    @Mock fit.iuh.innovation.service.innovation.support.InnovationAccess innovationAccess;

    @Mock
    fit.iuh.innovation.repository.council.CouncilInnovationRepository councilInnovationRepository;

    @Mock fit.iuh.innovation.repository.form.FormTemplateRepository formTemplateRepository;

    @Mock
    fit.iuh.innovation.repository.form.GeneratedDocumentRepository generatedDocumentRepository;

    @Mock fit.iuh.innovation.mapper.InnovationMapper innovationMapper;
    @Mock fit.iuh.innovation.service.form.MarkerDocumentService markerDocumentService;
    @InjectMocks private InnovationServiceImpl innovationService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext()
                .setAuthentication(new TestingAuthenticationToken("teacher", "password"));
    }

    @Test
    void createInnovation_shouldRejectInvalidAction() {
        User user = new User();
        user.setId("user-1");
        user.setPersonalId("teacher");
        when(userRepository.findByPersonalId("teacher")).thenReturn(Optional.of(user));

        InnovationCreateRequest request =
                new InnovationCreateRequest(
                        "Sáng kiến A",
                        "Mô tả",
                        "APPROVE",
                        false,
                        null,
                        List.of(),
                        List.of(),
                        List.of());

        AppException ex =
                assertThrows(AppException.class, () -> innovationService.createInnovation(request));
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

        AppException ex =
                assertThrows(AppException.class, () -> innovationService.submitInnovation("inn-1"));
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

        AppException ex =
                assertThrows(AppException.class, () -> innovationService.submitInnovation("inn-1"));
        assertEquals(ErrorCode.INNOVATION_NOT_DRAFT, ex.getErrorCode());
    }

    private void prepareExpiredSubmissionWindow() {
        User user = new User();
        user.setPersonalId("teacher");
        when(userRepository.findByPersonalId("teacher")).thenReturn(Optional.of(user));
        boundRound =
                InnovationRoundTestFixtures.scoring(
                        fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.KHOA);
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

    @Test
    void createWithSubmitCannotBypassDeadline() {
        prepareExpiredSubmissionWindow();
        when(innovationRoundRepository.findById("round-1")).thenReturn(Optional.of(boundRound));
        var request =
                new InnovationCreateRequest(
                        "Sáng kiến",
                        "",
                        "SUBMIT",
                        false,
                        null,
                        List.of(),
                        List.of(),
                        List.of(),
                        "round-1");
        assertEquals(
                ErrorCode.SUBMISSION_WINDOW_CLOSED,
                assertThrows(AppException.class, () -> innovationService.createInnovation(request))
                        .getErrorCode());
        verify(innovationRepository, never()).save(any());
    }

    @Test
    void updateWithSubmitCannotBypassDeadline() {
        prepareExpiredSubmissionWindow();
        Innovation draft = draft();
        var request =
                new InnovationCreateRequest(
                        "Sáng kiến", "", "SUBMIT", false, null, List.of(), List.of(), List.of());
        assertEquals(
                ErrorCode.SUBMISSION_WINDOW_CLOSED,
                assertThrows(
                                AppException.class,
                                () -> innovationService.updateInnovation("inn-1", request))
                        .getErrorCode());
        assertEquals(InnovationStatus.DRAFT, draft.getStatus());
        verify(innovationRepository, never()).save(any());
    }

    @Test
    void submitDraftCannotBypassDeadline() {
        prepareExpiredSubmissionWindow();
        Innovation draft = draft();
        assertEquals(
                ErrorCode.SUBMISSION_WINDOW_CLOSED,
                assertThrows(AppException.class, () -> innovationService.submitInnovation("inn-1"))
                        .getErrorCode());
        assertEquals(InnovationStatus.DRAFT, draft.getStatus());
    }

    @Test
    void submitNeedsEveryActiveForm() {
        User user = new User();
        user.setPersonalId("teacher");
        when(userRepository.findByPersonalId("teacher")).thenReturn(Optional.of(user));
        boundRound = InnovationRoundTestFixtures.accepting();
        boundRound.setId("round-1");
        Innovation draft = draft();
        draft.setId("inn-1");
        var mau1 =
                fit.iuh.innovation.entity.FormTemplate.builder()
                        .id("t1")
                        .name("Mẫu 1")
                        .templateType("MAU_1")
                        .build();
        when(formTemplateRepository.findByInnovationRoundIdAndStatus(
                        "round-1", fit.iuh.innovation.entity.enums.TemplateStatus.ACTIVE))
                .thenReturn(List.of(mau1));
        when(generatedDocumentRepository.findByInnovationId("inn-1")).thenReturn(List.of());
        var ex =
                assertThrows(AppException.class, () -> innovationService.submitInnovation("inn-1"));
        assertEquals(ErrorCode.INVALID_KEY, ex.getErrorCode());
        assertEquals(InnovationStatus.DRAFT, draft.getStatus());

        var doc = new fit.iuh.innovation.entity.GeneratedDocument();
        doc.setFormTemplate(mau1);
        when(generatedDocumentRepository.findByInnovationId("inn-1")).thenReturn(List.of(doc));
        innovationService.submitInnovation("inn-1");
        assertEquals(InnovationStatus.SUBMITTED, draft.getStatus());
    }

    /**
     * Nộp trễ (khoa gia hạn nộp trong lúc đang chấm): bài vừa nộp tự vào hội đồng Khoa đang mở, có
     * báo thành viên.
     */
    @Test
    void lateSubmissionDuringFacultyScoringIsPlacedIntoAnOpenCouncil() {
        var dept = fit.iuh.shared.entity.Department.builder().id("d1").build();
        User user = new User();
        user.setId("u1");
        user.setPersonalId("teacher");
        user.setDepartment(dept);
        when(userRepository.findByPersonalId("teacher")).thenReturn(Optional.of(user));
        boundRound =
                InnovationRoundTestFixtures.scoring(
                        fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.KHOA);
        var today = fit.iuh.innovation.service.innovation.support.InnovationSchedule.today();
        boundRound
                .getDepartmentSchedules()
                .add(
                        fit.iuh.innovation.entity.DepartmentRoundSchedule.builder()
                                .innovationRound(boundRound)
                                .department(dept)
                                .submissionStart(today.minusDays(7))
                                .submissionEnd(today.plusDays(1))
                                .scoringStart(today.minusDays(2))
                                .scoringEnd(today.plusDays(2))
                                .build());
        Innovation draft = draft();
        draft.setId("inn-1");
        draft.setUser(user);
        var distribution =
                mock(fit.iuh.innovation.service.council.CouncilDistributionService.class);
        when(distribution.distribute(any(), any(), any(), anyBoolean(), any(), anyBoolean()))
                .thenReturn(
                        new fit.iuh.innovation.dto.request.council.CouncilPlanning
                                .DistributeResponse(1, 0, List.of()));
        org.springframework.test.util.ReflectionTestUtils.setField(
                innovationService, "distribution", distribution);

        innovationService.submitInnovation("inn-1");

        assertEquals(InnovationStatus.SUBMITTED, draft.getStatus());
        verify(distribution)
                .distribute(
                        "round-1",
                        fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.KHOA,
                        "d1",
                        false,
                        "teacher",
                        true);
    }

    /**
     * SK-17: lưu lại sáng kiến giữ bản ghi (id) của đồng tác giả còn trong danh sách, để dòng Bảng
     * 2 đã nhập không bị mất.
     */
    @Test
    void updateKeepsTheSameCoAuthorRecords() {
        login();
        boundRound = InnovationRoundTestFixtures.accepting();
        boundRound.setId("round-1");
        var draft = draft();
        var gv8 = User.builder().id("u-gv8").fullName("ThS. Lâm Gia Huy").build();
        var kept =
                fit.iuh.innovation.entity.CoInnovation.builder()
                        .id("co-1")
                        .innovation(draft)
                        .user(gv8)
                        .coInnovatorFullName("ThS. Lâm Gia Huy")
                        .build();
        var manual =
                fit.iuh.innovation.entity.CoInnovation.builder()
                        .id("co-2")
                        .innovation(draft)
                        .coInnovatorFullName("Nguyễn Văn Ngoài")
                        .build();
        var dropped =
                fit.iuh.innovation.entity.CoInnovation.builder()
                        .id("co-3")
                        .innovation(draft)
                        .coInnovatorFullName("Người bị bỏ")
                        .build();
        draft.getCoInnovation().addAll(List.of(kept, manual, dropped));
        when(userRepository.findById("u-gv8")).thenReturn(Optional.of(gv8));
        when(innovationRepository.save(draft)).thenReturn(draft);
        var request =
                new InnovationCreateRequest(
                        "Sáng kiến",
                        "",
                        "DRAFT",
                        true,
                        null,
                        List.of(),
                        List.of(),
                        List.of(
                                new fit.iuh.innovation.dto.request.innovation
                                        .InnovationCoInnovationRequest(null, null, null, "u-gv8"),
                                new fit.iuh.innovation.dto.request.innovation
                                        .InnovationCoInnovationRequest(
                                        "nguyễn văn ngoài ", "Công ty X", "0909", null),
                                new fit.iuh.innovation.dto.request.innovation
                                        .InnovationCoInnovationRequest(
                                        "Người mới", null, null, null)),
                        "round-1");

        innovationService.updateInnovation("inn-1", request);

        var ids =
                draft.getCoInnovation().stream()
                        .map(fit.iuh.innovation.entity.CoInnovation::getId)
                        .toList();
        assertEquals(3, draft.getCoInnovation().size());
        assertTrue(
                ids.contains("co-1") && ids.contains("co-2") && !ids.contains("co-3"),
                ids.toString());
        assertEquals("Công ty X", manual.getCoInnovatorDepartmentName());
        assertTrue(
                draft.getCoInnovation().stream()
                        .anyMatch(c -> "Người mới".equals(c.getCoInnovatorFullName())));
    }

    private void login() {
        when(userRepository.findByPersonalId("teacher"))
                .thenReturn(Optional.of(User.builder().personalId("teacher").build()));
    }

    private InnovationCreateRequest request(String roundId, String action) {
        return new InnovationCreateRequest(
                "Sáng kiến", "", action, true, null, List.of(), List.of(), List.of(), roundId);
    }

    @Test
    void creationRequiresExplicitRoundEvenForDraft() {
        login();
        for (String action : List.of("DRAFT", "SUBMIT")) {
            assertEquals(
                    ErrorCode.INNOVATION_ROUND_REQUIRED,
                    assertThrows(
                                    AppException.class,
                                    () -> innovationService.createInnovation(request(null, action)))
                            .getErrorCode());
        }
        verify(innovationRepository, never()).save(any());
        verify(innovationRoundRepository, never()).findAll();
    }

    @Test
    void creationRejectsUnknownRound() {
        login();
        when(innovationRoundRepository.findById("missing")).thenReturn(Optional.empty());
        assertEquals(
                ErrorCode.INNOVATION_ROUND_NOT_FOUND,
                assertThrows(
                                AppException.class,
                                () ->
                                        innovationService.createInnovation(
                                                request("missing", "DRAFT")))
                        .getErrorCode());
        verify(innovationRepository, never()).save(any());
    }

    @ParameterizedTest
    @EnumSource(
            value = InnovationRoundStatus.class,
            names = {"DRAFT", "DISABLED", "COMPLETE"})
    void creationRejectsClosedOrUnpublishedRound(InnovationRoundStatus status) {
        login();
        var round = InnovationRoundTestFixtures.accepting();
        round.setInnovationRoundStatus(status);
        when(innovationRoundRepository.findById("round-1")).thenReturn(Optional.of(round));
        assertEquals(
                ErrorCode.SUBMISSION_WINDOW_CLOSED,
                assertThrows(
                                AppException.class,
                                () ->
                                        innovationService.createInnovation(
                                                request("round-1", "DRAFT")))
                        .getErrorCode());
        verify(innovationRepository, never()).save(any());
    }

    @Test
    void boundDraftCannotSwitchToAnotherRound() {
        login();
        boundRound = InnovationRoundTestFixtures.accepting();
        var draft = draft();
        assertEquals(
                ErrorCode.INVALID_INNOVATION_ROUND,
                assertThrows(
                                AppException.class,
                                () ->
                                        innovationService.updateInnovation(
                                                "inn-1", request("another-round", "SUBMIT")))
                        .getErrorCode());
        assertEquals(boundRound, draft.getInnovationRound());
        verify(innovationRepository, never()).save(any());
    }

    @Test
    void legacyUnboundDraftCannotImplicitlyChooseAnOpenRound() {
        login();
        draft();
        assertEquals(
                ErrorCode.INNOVATION_ROUND_REQUIRED,
                assertThrows(AppException.class, () -> innovationService.submitInnovation("inn-1"))
                        .getErrorCode());
        verify(innovationRoundRepository, never()).findAll();
    }

    @Test
    void activeRoundLookupRejectsAmbiguousSelection() {
        when(innovationRoundRepository.findAll())
                .thenReturn(
                        List.of(
                                InnovationRoundTestFixtures.accepting(),
                                InnovationRoundTestFixtures.accepting()));
        assertEquals(
                ErrorCode.INNOVATION_ROUND_AMBIGUOUS,
                assertThrows(AppException.class, () -> innovationService.checkInnovationRound())
                        .getErrorCode());
    }

    @Test
    void activeRoundLookupRejectsScoringRound() {
        when(innovationRoundRepository.findAll())
                .thenReturn(
                        List.of(
                                InnovationRoundTestFixtures.scoring(
                                        fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum
                                                .KHOA)));
        assertEquals(
                ErrorCode.SUBMISSION_WINDOW_CLOSED,
                assertThrows(AppException.class, () -> innovationService.checkInnovationRound())
                        .getErrorCode());
    }

    private Innovation adminDeletionFixture(InnovationStatus status) {
        var admin = new User();
        admin.setId("admin");
        admin.setPersonalId("teacher");
        admin.setRoles(
                java.util.Set.of(
                        fit.iuh.shared.entity.Role.builder()
                                .name("QUAN_TRI_VIEN_QLKH_HTQT")
                                .build()));
        var author = new User();
        author.setId("author");
        var innovation = new Innovation();
        innovation.setId("inn-1");
        innovation.setUser(author);
        innovation.setStatus(status);
        when(innovationRepository.findById("inn-1")).thenReturn(Optional.of(innovation));
        when(userRepository.findByPersonalId("teacher")).thenReturn(Optional.of(admin));
        return innovation;
    }

    @Test
    void adminCannotDeleteAnInnovationThatEnteredReview() {
        var approved = adminDeletionFixture(InnovationStatus.FINAL_APPROVED);
        assertThrows(AppException.class, () -> innovationService.deleteInnovation("inn-1"));
        org.mockito.Mockito.verify(innovationRepository, org.mockito.Mockito.never())
                .delete(approved);
    }

    @Test
    void adminCannotDeleteASubmittedInnovationAlreadyInACouncil() {
        var submitted = adminDeletionFixture(InnovationStatus.SUBMITTED);
        when(councilInnovationRepository.existsByInnovation_Id("inn-1")).thenReturn(true);
        assertThrows(AppException.class, () -> innovationService.deleteInnovation("inn-1"));
        org.mockito.Mockito.verify(innovationRepository, org.mockito.Mockito.never())
                .delete(submitted);
    }

    @Test
    void adminDeletesASubmittedInnovationNotYetInACouncil() {
        var submitted = adminDeletionFixture(InnovationStatus.SUBMITTED);
        innovationService.deleteInnovation("inn-1");
        org.mockito.Mockito.verify(innovationRepository).delete(submitted);
    }
}
