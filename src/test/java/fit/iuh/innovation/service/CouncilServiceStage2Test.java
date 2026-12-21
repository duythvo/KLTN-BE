package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.dto.request.council.CouncilAssignInnovationRequest;
import fit.iuh.innovation.dto.request.council.CouncilDecisionRequest;
import fit.iuh.innovation.dto.request.council.CouncilScoreRequest;
import fit.iuh.innovation.dto.request.council.CouncilUpdateRequest;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.entity.enums.CouncilRole;
import fit.iuh.innovation.entity.enums.CouncilStatus;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.mapper.CouncilMapper;
import fit.iuh.innovation.repository.council.CouncilInnovationRepository;
import fit.iuh.innovation.repository.council.CouncilMemberRepository;
import fit.iuh.innovation.repository.council.CouncilRepository;
import fit.iuh.innovation.repository.council.ReviewScoreRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.innovation.service.council.impl.CouncilServiceImpl;
import fit.iuh.shared.constant.PredefinedRole;
import fit.iuh.shared.entity.Role;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;

/** Unit test cho Giai đoạn 2: state machine, complete, decision, CRUD điểm, soft delete. */
@ExtendWith(MockitoExtension.class)
class CouncilServiceStage2Test {

    @Mock private CouncilRepository councilRepository;
    @Mock private CouncilMemberRepository councilMemberRepository;
    @Mock private CouncilInnovationRepository councilInnovationRepository;
    @Mock private ReviewScoreRepository reviewScoreRepository;
    @Mock private DepartmentRepository departmentRepository;
    @Mock private UserRepository userRepository;
    @Mock private InnovationRepository innovationRepository;
    @Mock private InnovationRoundRepository innovationRoundRepository;
    @Mock private CouncilMapper councilMapper;

    @Mock fit.iuh.innovation.service.council.SchoolVotingService schoolVoting;
    @Mock fit.iuh.innovation.service.council.CouncilDistributionService distribution;
    @Mock fit.iuh.innovation.repository.AdminAuditRepository audit;
    @Mock fit.iuh.notification.service.NotificationService notifications;

    @InjectMocks private CouncilServiceImpl councilService;

    private User currentUser;

    @BeforeEach
    void setUp() {
        lenient()
                .when(councilRepository.lockById(anyString()))
                .thenAnswer(
                        inv ->
                                councilRepository
                                        .findDetailById(inv.getArgument(0))
                                        .or(() -> councilRepository.findById(inv.getArgument(0))));
        lenient()
                .when(innovationRoundRepository.findForCouncilCreation(anyString()))
                .thenAnswer(inv -> innovationRoundRepository.findById(inv.getArgument(0)));
        currentUser =
                User.builder()
                        .id("u-me")
                        .personalId("me")
                        .fullName("Tôi")
                        .roles(Set.of(Role.builder().name(PredefinedRole.ADMIN_ROLE).build()))
                        .build();
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new fit.iuh.innovation.support.UserRolesAuthentication(
                                "me", () -> userRepository.findByPersonalId("me").orElse(null)));
        lenient().when(userRepository.findByPersonalId("me")).thenReturn(Optional.of(currentUser));
    }

    private Council council(CouncilStatus status, ReviewCouncilLevelEnum level) {
        var round = InnovationRoundTestFixtures.scoring(level);
        return Council.builder()
                .id("c1")
                .code("HD-01")
                .name("Hội đồng")
                .status(status)
                .reviewCouncilLevelEnum(level)
                .innovationRound(round)
                .councilMembers(new java.util.HashSet<>())
                .councilInnovations(new java.util.HashSet<>())
                .build();
    }

    private CouncilMember member(Council council, User user, CouncilRole role) {
        return CouncilMember.builder()
                .id("cm-" + user.getId())
                .council(council)
                .user(user)
                .user(user)
                .role(role)
                .build();
    }

    /**
     * Hội đồng 3 người (tôi là người thứ ba), hai người kia đã chấm 100; tôi sửa phiếu của mình
     * thành 30.
     */
    private ReviewScore deviatingCouncil(ReviewScore.DeviationStatus mine) {
        var council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        council.setCreatedBy("QLK001");
        var idea =
                Innovation.builder()
                        .id("i1")
                        .isScore(true)
                        .innovationName("Sáng kiến A")
                        .status(InnovationStatus.PENDING_KHOA_REVIEW)
                        .build();
        var a = member(council, User.builder().id("u-a").build(), CouncilRole.CHU_TICH);
        var b = member(council, User.builder().id("u-b").build(), CouncilRole.THU_KY);
        var me = member(council, currentUser, CouncilRole.UY_VIEN);
        council.getCouncilMembers().addAll(List.of(a, b, me));
        var s1 =
                ReviewScore.builder()
                        .id("s1")
                        .innovation(idea)
                        .councilMember(a)
                        .actualScore(100)
                        .build();
        var s2 =
                ReviewScore.builder()
                        .id("s2")
                        .innovation(idea)
                        .councilMember(b)
                        .actualScore(100)
                        .build();
        var s3 =
                ReviewScore.builder()
                        .id("s3")
                        .innovation(idea)
                        .councilMember(me)
                        .actualScore(95)
                        .deviationStatus(mine)
                        .build();
        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(
                        Optional.of(
                                CouncilInnovation.builder()
                                        .council(council)
                                        .innovation(idea)
                                        .build()));
        when(reviewScoreRepository.findById("s3")).thenReturn(Optional.of(s3));
        when(reviewScoreRepository.save(any(ReviewScore.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(List.of(s1, s2, s3));
        lenient()
                .when(userRepository.findByPersonalId("QLK001"))
                .thenReturn(Optional.of(User.builder().id("u-qlk").personalId("QLK001").build()));
        return s3;
    }

    @Test
    @SuppressWarnings("unchecked")
    void flaggingASheetNotifiesTheCouncilCreatorOnce() {
        var mine = deviatingCouncil(ReviewScore.DeviationStatus.NONE);
        councilService.updateScore(
                "c1",
                "i1",
                "s3",
                new CouncilScoreRequest(0, null, InnovationRoundTestFixtures.scoreContent(30)));
        assertEquals(ReviewScore.DeviationStatus.FLAGGED, mine.getDeviationStatus());
        var sent = org.mockito.ArgumentCaptor.forClass(java.util.Collection.class);
        verify(notifications, times(1)).send(sent.capture());
        var messages =
                List.copyOf(
                        (java.util.Collection<
                                        fit.iuh.notification.service.NotificationService.Message>)
                                sent.getValue());
        assertEquals(1, messages.size());
        assertEquals("u-qlk", messages.getFirst().userId());
        assertEquals(
                fit.iuh.notification.entity.Notification.Type.SCORE_DEVIATION_FLAGGED,
                messages.getFirst().type());
        assertEquals("/councils/c1", messages.getFirst().link());
    }

    @Test
    void stillFlaggedSheetDoesNotNotifyAgain() {
        var mine = deviatingCouncil(ReviewScore.DeviationStatus.FLAGGED);
        councilService.updateScore(
                "c1",
                "i1",
                "s3",
                new CouncilScoreRequest(0, null, InnovationRoundTestFixtures.scoreContent(30)));
        assertEquals(ReviewScore.DeviationStatus.FLAGGED, mine.getDeviationStatus());
        verify(notifications, never()).send(any());
    }

    @Test
    void memberAlreadyInAnotherCouncilOfSameLevelIsRejected() {
        var council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        var lecturer =
                User.builder()
                        .id("u-x")
                        .fullName("Nguyễn Văn X")
                        .roles(
                                java.util.Set.of(
                                        fit.iuh.shared.entity.Role.builder()
                                                .name("GIANG_VIEN")
                                                .build()))
                        .build();
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(userRepository.findById("u-x")).thenReturn(Optional.of(lecturer));
        when(councilMemberRepository.existsInOtherCouncil(
                        "u-x", "round-1", ReviewCouncilLevelEnum.KHOA, "c1"))
                .thenReturn(true);
        var error =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.addMember(
                                        "c1",
                                        new fit.iuh.innovation.dto.request.council
                                                .CouncilMemberCreateRequest(
                                                "u-x", CouncilRole.UY_VIEN)));
        assertTrue(error.getMessage().contains("đã thuộc một hội đồng"), error.getMessage());
    }

    @Test
    void memberFreeAtThisLevelCanBeAdded() {
        var council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.TRUONG);
        var lecturer =
                User.builder()
                        .id("u-x")
                        .fullName("Nguyễn Văn X")
                        .roles(
                                java.util.Set.of(
                                        fit.iuh.shared.entity.Role.builder()
                                                .name("GIANG_VIEN")
                                                .build()))
                        .build();
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(userRepository.findById("u-x")).thenReturn(Optional.of(lecturer));
        when(councilMemberRepository.existsInOtherCouncil(
                        "u-x", "round-1", ReviewCouncilLevelEnum.TRUONG, "c1"))
                .thenReturn(false);
        lenient()
                .when(councilMemberRepository.saveAndFlush(any(CouncilMember.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        lenient()
                .when(councilRepository.save(any(Council.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        assertDoesNotThrow(
                () ->
                        councilService.addMember(
                                "c1",
                                new fit.iuh.innovation.dto.request.council
                                        .CouncilMemberCreateRequest("u-x", CouncilRole.UY_VIEN)));
        verify(councilMemberRepository)
                .existsInOtherCouncil("u-x", "round-1", ReviewCouncilLevelEnum.TRUONG, "c1");
    }

    @Test
    void completeCouncilIsBlockedWhileADeviationIsPending() {
        var council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        var idea =
                Innovation.builder()
                        .id("i1")
                        .isScore(true)
                        .status(InnovationStatus.PENDING_KHOA_REVIEW)
                        .build();
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_Id("c1"))
                .thenReturn(
                        List.of(
                                CouncilInnovation.builder()
                                        .council(council)
                                        .innovation(idea)
                                        .build()));
        when(reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(
                        List.of(
                                ReviewScore.builder()
                                        .id("s1")
                                        .innovation(idea)
                                        .actualScore(90)
                                        .build(),
                                ReviewScore.builder()
                                        .id("s2")
                                        .innovation(idea)
                                        .actualScore(88)
                                        .build(),
                                ReviewScore.builder()
                                        .id("s3")
                                        .innovation(idea)
                                        .actualScore(40)
                                        .deviationStatus(ReviewScore.DeviationStatus.FLAGGED)
                                        .build()));
        var error = assertThrows(AppException.class, () -> councilService.completeCouncil("c1"));
        assertTrue(error.getMessage().contains("1 phiếu lệch chưa xử lý"), error.getMessage());
        assertNotEquals(CouncilStatus.COMPLETED, council.getStatus());
        assertEquals(InnovationStatus.PENDING_KHOA_REVIEW, idea.getStatus());
    }

    @Test
    void trackingOnlyInnovationDoesNotBlockClosingCouncil() {
        var council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        var tracked =
                Innovation.builder()
                        .id("tracking")
                        .isScore(false)
                        .status(InnovationStatus.SUBMITTED)
                        .build();
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_Id("c1"))
                .thenReturn(
                        List.of(
                                CouncilInnovation.builder()
                                        .council(council)
                                        .innovation(tracked)
                                        .build()));
        councilService.completeCouncil("c1");
        assertEquals(CouncilStatus.COMPLETED, council.getStatus());
        assertEquals(InnovationStatus.SUBMITTED, tracked.getStatus());
        verifyNoInteractions(reviewScoreRepository);
    }

    @Test
    void trackingOnlyInnovationCannotReceiveAScore() {
        var council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        var tracked =
                Innovation.builder()
                        .id("tracking")
                        .isScore(false)
                        .status(InnovationStatus.SUBMITTED)
                        .build();
        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(innovationRepository.findById("tracking")).thenReturn(Optional.of(tracked));
        when(councilInnovationRepository.existsByCouncil_IdAndInnovation_Id("c1", "tracking"))
                .thenReturn(true);
        when(councilMemberRepository.findByCouncil_IdAndUser_Id("c1", currentUser.getId()))
                .thenReturn(Optional.of(member(council, currentUser, CouncilRole.UY_VIEN)));
        assertEquals(
                ErrorCode.INVALID_INNOVATION_STATUS,
                assertThrows(
                                AppException.class,
                                () ->
                                        councilService.scoreInnovation(
                                                "c1",
                                                "tracking",
                                                new CouncilScoreRequest(80, null, null)))
                        .getErrorCode());
        verifyNoInteractions(reviewScoreRepository);
    }

    // ── T2.1: state machine ────────────────────────────────────────────────────

    @Test
    void updateCouncil_rejectsIllegalTransition_NewToCompleted() {
        Council council = council(CouncilStatus.NEW, ReviewCouncilLevelEnum.KHOA);
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.updateCouncil(
                                        "c1",
                                        new CouncilUpdateRequest(
                                                "Tên mới", null, CouncilStatus.COMPLETED)));
        assertEquals(ErrorCode.COUNCIL_STATUS_TRANSITION_INVALID, ex.getErrorCode());
    }

    @Test
    void updateCouncil_rejectsModificationAfterCompleted() {
        when(councilRepository.findDetailById("c1"))
                .thenReturn(
                        Optional.of(council(CouncilStatus.COMPLETED, ReviewCouncilLevelEnum.KHOA)));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.updateCouncil(
                                        "c1", new CouncilUpdateRequest("Tên mới", null, null)));
        assertEquals(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY, ex.getErrorCode());
    }

    @Test
    void updateCouncil_allowsNewToInProgress() {
        Council council = council(CouncilStatus.NEW, ReviewCouncilLevelEnum.KHOA);
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(councilRepository.save(any(Council.class))).thenAnswer(i -> i.getArgument(0));
        when(councilMapper.toCouncilResponse(any(Council.class))).thenReturn(null);

        councilService.updateCouncil(
                "c1", new CouncilUpdateRequest(null, null, CouncilStatus.IN_PROGRESS));
        assertEquals(CouncilStatus.IN_PROGRESS, council.getStatus());
    }

    @Test
    void updateCouncil_rejectsFinishAtInPast() {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.updateCouncil(
                                        "c1",
                                        new CouncilUpdateRequest(
                                                null,
                                                new java.util.Date(
                                                        System.currentTimeMillis() - 60_000),
                                                null)));
        assertEquals(ErrorCode.COUNCIL_FINISH_AT_INVALID, ex.getErrorCode());
    }

    // ── T2.2: complete ─────────────────────────────────────────────────────────

    @Test
    void complete_rejectsWhenCouncilCancelled() {
        when(councilRepository.findDetailById("c1"))
                .thenReturn(
                        Optional.of(council(CouncilStatus.CANCELLED, ReviewCouncilLevelEnum.KHOA)));

        AppException ex =
                assertThrows(AppException.class, () -> councilService.completeCouncil("c1"));
        assertEquals(ErrorCode.COUNCIL_STATUS_INVALID, ex.getErrorCode());
    }

    @Test
    void complete_rejectsWhenAlreadyCompleted() {
        when(councilRepository.findDetailById("c1"))
                .thenReturn(
                        Optional.of(council(CouncilStatus.COMPLETED, ReviewCouncilLevelEnum.KHOA)));

        AppException ex =
                assertThrows(AppException.class, () -> councilService.completeCouncil("c1"));
        assertEquals(ErrorCode.COUNCIL_STATUS_TRANSITION_INVALID, ex.getErrorCode());
    }

    @Test
    void complete_rejectsWhenNoInnovationAssigned() {
        when(councilRepository.findDetailById("c1"))
                .thenReturn(
                        Optional.of(
                                council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA)));
        when(councilInnovationRepository.findByCouncil_Id("c1")).thenReturn(List.of());

        AppException ex =
                assertThrows(AppException.class, () -> councilService.completeCouncil("c1"));
        assertEquals(ErrorCode.COUNCIL_HAS_NO_INNOVATION, ex.getErrorCode());
    }

    @Test
    void complete_rejectsWhenNotAllMembersScored() {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        User u1 = User.builder().id("u1").build();
        User u2 = User.builder().id("u2").build();
        council.getCouncilMembers().add(member(council, u1, CouncilRole.CHU_TICH));
        council.getCouncilMembers().add(member(council, u2, CouncilRole.THU_KY));
        council.getCouncilMembers()
                .add(member(council, User.builder().id("u3").build(), CouncilRole.UY_VIEN));

        CouncilInnovation ci =
                CouncilInnovation.builder()
                        .id("ci1")
                        .council(council)
                        .innovation(
                                Innovation.builder()
                                        .isScore(true)
                                        .id("i1")
                                        .status(InnovationStatus.PENDING_KHOA_REVIEW)
                                        .build())
                        .build();

        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_Id("c1")).thenReturn(List.of(ci));
        when(reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(
                        List.of(
                                score(council, u1, ci.getInnovation()),
                                score(council, u2, ci.getInnovation())));

        AppException ex =
                assertThrows(AppException.class, () -> councilService.completeCouncil("c1"));
        assertEquals(ErrorCode.COUNCIL_INNOVATION_NOT_ALL_SCORED, ex.getErrorCode());
        assertEquals(CouncilStatus.IN_PROGRESS, council.getStatus());
    }

    @Test
    void complete_succeedsWhenAllScored() {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        council.getCouncilMembers()
                .add(member(council, User.builder().id("u1").build(), CouncilRole.CHU_TICH));
        council.getCouncilMembers()
                .add(member(council, User.builder().id("u2").build(), CouncilRole.THU_KY));
        council.getCouncilMembers()
                .add(member(council, User.builder().id("u3").build(), CouncilRole.UY_VIEN));

        CouncilInnovation ci =
                CouncilInnovation.builder()
                        .id("ci1")
                        .council(council)
                        .innovation(
                                Innovation.builder()
                                        .isScore(true)
                                        .id("i1")
                                        .status(InnovationStatus.PENDING_KHOA_REVIEW)
                                        .build())
                        .build();

        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_Id("c1")).thenReturn(List.of(ci));
        when(reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(
                        council.getCouncilMembers().stream()
                                .map(
                                        m ->
                                                ReviewScore.builder()
                                                        .councilMember(m)
                                                        .innovation(ci.getInnovation())
                                                        .actualScore(80)
                                                        .build())
                                .toList());
        when(councilRepository.save(any(Council.class))).thenAnswer(i -> i.getArgument(0));
        when(councilMapper.toCouncilResponse(any(Council.class))).thenReturn(null);

        councilService.completeCouncil("c1");
        assertEquals(CouncilStatus.COMPLETED, council.getStatus());
        assertEquals(InnovationStatus.KHOA_APPROVED, ci.getInnovation().getStatus());
    }

    // ── T2.3: decision ─────────────────────────────────────────────────────────

    @Test
    void decision_rejectsWhenCouncilNotCompleted() {
        when(councilRepository.findById("c1"))
                .thenReturn(
                        Optional.of(
                                council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA)));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.decideInnovation(
                                        "c1", "i1", new CouncilDecisionRequest("APPROVED", null)));
        assertEquals(ErrorCode.COUNCIL_NOT_COMPLETED, ex.getErrorCode());
    }

    @Test
    void decision_rejectsWhenInnovationNotAssigned() {
        when(councilRepository.findById("c1"))
                .thenReturn(
                        Optional.of(council(CouncilStatus.COMPLETED, ReviewCouncilLevelEnum.KHOA)));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(Optional.empty());

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.decideInnovation(
                                        "c1", "i1", new CouncilDecisionRequest("APPROVED", null)));
        assertEquals(ErrorCode.INNOVATION_NOT_ASSIGNED_TO_COUNCIL, ex.getErrorCode());
    }

    @Test
    void decision_approveKhoa_setsKhoaApproved() {
        Council council = council(CouncilStatus.COMPLETED, ReviewCouncilLevelEnum.KHOA);
        Innovation innovation =
                Innovation.builder()
                        .isScore(true)
                        .id("i1")
                        .status(InnovationStatus.PENDING_KHOA_REVIEW)
                        .build();

        ReviewScore submitted = score(council, currentUser, innovation);
        submitted.setActualScore(80);
        when(reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(List.of(submitted));
        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(
                        Optional.of(
                                CouncilInnovation.builder()
                                        .id("ci1")
                                        .council(council)
                                        .innovation(innovation)
                                        .build()));
        when(innovationRepository.findById("i1")).thenReturn(Optional.of(innovation));
        when(innovationRepository.save(any(Innovation.class))).thenAnswer(i -> i.getArgument(0));

        var result =
                councilService.decideInnovation(
                        "c1", "i1", new CouncilDecisionRequest("APPROVED", "Đạt"));

        assertEquals(InnovationStatus.KHOA_APPROVED, innovation.getStatus());
        assertEquals(InnovationStatus.KHOA_APPROVED, result.newStatus());
        assertEquals("APPROVED", result.decision());
    }

    @Test
    void decision_rejectTruong_setsTruongRejected() {
        Council council = council(CouncilStatus.COMPLETED, ReviewCouncilLevelEnum.TRUONG);
        Innovation innovation =
                Innovation.builder()
                        .id("i1")
                        .isScore(true)
                        .status(InnovationStatus.PENDING_TRUONG_REVIEW)
                        .build();
        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(
                        Optional.of(CouncilInnovation.builder().innovation(innovation).build()));
        when(innovationRepository.findById("i1")).thenReturn(Optional.of(innovation));
        assertThrows(
                AppException.class,
                () ->
                        councilService.decideInnovation(
                                "c1", "i1", new CouncilDecisionRequest("REJECTED", null)));
        assertEquals(InnovationStatus.PENDING_TRUONG_REVIEW, innovation.getStatus());
        verify(innovationRepository, never()).save(any());
    }

    @Test
    void decision_rejectsAlreadyDecidedInnovation() {
        Council council = council(CouncilStatus.COMPLETED, ReviewCouncilLevelEnum.KHOA);
        Innovation innovation =
                Innovation.builder()
                        .isScore(true)
                        .id("i1")
                        .status(InnovationStatus.KHOA_APPROVED)
                        .build();

        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(
                        Optional.of(
                                CouncilInnovation.builder()
                                        .id("ci1")
                                        .council(council)
                                        .innovation(innovation)
                                        .build()));
        when(innovationRepository.findById("i1")).thenReturn(Optional.of(innovation));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.decideInnovation(
                                        "c1", "i1", new CouncilDecisionRequest("REJECTED", null)));
        assertEquals(ErrorCode.INNOVATION_ALREADY_DECIDED, ex.getErrorCode());
        assertEquals(InnovationStatus.KHOA_APPROVED, innovation.getStatus());
    }

    static java.util.stream.Stream<Arguments> scoreOutcomes() {
        return java.util.stream.Stream.of(ReviewCouncilLevelEnum.KHOA)
                .flatMap(
                        level ->
                                java.util.stream.Stream.of(
                                        Arguments.of(level, java.util.Arrays.asList(0), false),
                                        Arguments.of(level, java.util.Arrays.asList(79, 80), false),
                                        Arguments.of(
                                                level, java.util.Arrays.asList(79, 80, 80), false),
                                        Arguments.of(level, java.util.Arrays.asList(80), true),
                                        Arguments.of(level, java.util.Arrays.asList(70, 90), true),
                                        Arguments.of(
                                                level, java.util.Arrays.asList(80, 81, 80), true),
                                        Arguments.of(level, java.util.Arrays.asList(100), true),
                                        Arguments.of(
                                                level, java.util.Arrays.asList(80, 80), true)));
    }

    @ParameterizedTest
    @MethodSource("scoreOutcomes")
    void decision_usesUnroundedMeanOfScoredPeopleInsteadOfRequestedDecision(
            ReviewCouncilLevelEnum level, List<Integer> points, boolean approved) {
        Council council = council(CouncilStatus.COMPLETED, level);
        Innovation innovation =
                Innovation.builder()
                        .isScore(true)
                        .id("i1")
                        .status(
                                level == ReviewCouncilLevelEnum.KHOA
                                        ? InnovationStatus.PENDING_KHOA_REVIEW
                                        : InnovationStatus.PENDING_TRUONG_REVIEW)
                        .build();
        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(
                        Optional.of(CouncilInnovation.builder().innovation(innovation).build()));
        when(innovationRepository.findById("i1")).thenReturn(Optional.of(innovation));
        when(reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(
                        java.util.stream.IntStream.range(0, points.size())
                                .mapToObj(
                                        index -> {
                                            var submitted =
                                                    score(
                                                            council,
                                                            User.builder()
                                                                    .id("voter-" + index)
                                                                    .build(),
                                                            innovation);
                                            submitted.setActualScore(points.get(index));
                                            return submitted;
                                        })
                                .toList());

        var result =
                councilService.decideInnovation(
                        "c1",
                        "i1",
                        new CouncilDecisionRequest(approved ? "REJECTED" : "APPROVED", null));

        assertEquals(approved ? "APPROVED" : "REJECTED", result.decision());
        assertEquals(
                level == ReviewCouncilLevelEnum.KHOA
                        ? (approved
                                ? InnovationStatus.KHOA_APPROVED
                                : InnovationStatus.KHOA_REJECTED)
                        : (approved
                                ? InnovationStatus.FINAL_APPROVED
                                : InnovationStatus.TRUONG_REJECTED),
                innovation.getStatus());
        verify(innovationRepository).save(innovation);
    }

    @ParameterizedTest
    // PENDING_TRUONG_REVIEW không còn ở đây: bài "Chờ chấm Trường" không thuộc hội đồng nào
    // (hội đồng cũ đã huỷ) được phân công lại
    @EnumSource(
            value = InnovationStatus.class,
            names = {"SUBMITTED", "PENDING_KHOA_REVIEW", "KHOA_REJECTED"})
    void schoolAssignment_requiresFacultyApproval(InnovationStatus status) {
        Council council = council(CouncilStatus.NEW, ReviewCouncilLevelEnum.TRUONG);
        Innovation innovation =
                Innovation.builder()
                        .isScore(true)
                        .id("i1")
                        .status(status)
                        .innovationRound(council.getInnovationRound())
                        .build();
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(innovationRepository.findAllById(List.of("i1"))).thenReturn(List.of(innovation));
        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.assignInnovationsToCouncil(
                                        "c1", new CouncilAssignInnovationRequest(List.of("i1"))));
        assertEquals(ErrorCode.INVALID_INNOVATION_STATUS, ex.getErrorCode());
        verify(councilInnovationRepository, never()).saveAll(any());
    }

    @ParameterizedTest
    @EnumSource(
            value = InnovationStatus.class,
            names = {"DRAFT", "KHOA_APPROVED", "TRUONG_REJECTED", "FINAL_APPROVED"})
    void publishing_requiresSchoolApproval(InnovationStatus status) {
        AppException error =
                assertThrows(
                        AppException.class, () -> councilService.publishInnovation("c1", "i1"));
        assertEquals(ErrorCode.INVALID_INNOVATION_STATUS, error.getErrorCode());
        verifyNoInteractions(innovationRepository, reviewScoreRepository);
    }

    @Test
    void publishing_keepsSchoolApprovalSeparateFromPublication() {
        AppException error =
                assertThrows(
                        AppException.class, () -> councilService.publishInnovation("c1", "i1"));
        assertEquals(ErrorCode.INVALID_INNOVATION_STATUS, error.getErrorCode());
        verifyNoInteractions(innovationRepository, reviewScoreRepository);
    }

    @ParameterizedTest
    @CsvSource({"KHOA,COMPLETED", "TRUONG,IN_PROGRESS", "TRUONG,CANCELLED"})
    void publishing_requiresCompletedSchoolCouncil(
            ReviewCouncilLevelEnum level, CouncilStatus status) {
        AppException error =
                assertThrows(
                        AppException.class, () -> councilService.publishInnovation("c1", "i1"));
        assertEquals(ErrorCode.INVALID_INNOVATION_STATUS, error.getErrorCode());
        verifyNoInteractions(innovationRepository, reviewScoreRepository);
    }

    @Test
    void decision_doesNotApproveWithoutScores() {
        Council council = council(CouncilStatus.COMPLETED, ReviewCouncilLevelEnum.KHOA);
        Innovation innovation =
                Innovation.builder()
                        .isScore(true)
                        .id("i1")
                        .status(InnovationStatus.PENDING_KHOA_REVIEW)
                        .build();
        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(
                        Optional.of(CouncilInnovation.builder().innovation(innovation).build()));
        when(innovationRepository.findById("i1")).thenReturn(Optional.of(innovation));
        assertThrows(
                AppException.class,
                () ->
                        councilService.decideInnovation(
                                "c1", "i1", new CouncilDecisionRequest("APPROVED", null)));
        verify(innovationRepository, never()).save(any());
    }

    // ── T2.4/T2.5: update & delete score ───────────────────────────────────────

    private ReviewScore score(Council council, User owner, Innovation innovation) {
        CouncilMember cm =
                CouncilMember.builder()
                        .id("cm-" + owner.getId())
                        .council(council)
                        .user(owner)
                        .role(CouncilRole.UY_VIEN)
                        .build();
        council.getCouncilMembers().add(cm);
        return ReviewScore.builder()
                .id("s1")
                .innovation(innovation)
                .councilMember(cm)
                .actualScore(70)
                .build();
    }

    private void prepareScoreFixture(Council council, ReviewScore score) {
        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(
                        Optional.of(
                                CouncilInnovation.builder()
                                        .id("ci1")
                                        .council(council)
                                        .innovation(score.getInnovation())
                                        .build()));
        when(reviewScoreRepository.findById("s1")).thenReturn(Optional.of(score));
        when(userRepository.findByPersonalId("me")).thenReturn(Optional.of(currentUser));
    }

    @Test
    void updateScore_rejectsWhenCouncilCompleted() {
        when(councilRepository.findById("c1"))
                .thenReturn(
                        Optional.of(council(CouncilStatus.COMPLETED, ReviewCouncilLevelEnum.KHOA)));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.updateScore(
                                        "c1", "i1", "s1", new CouncilScoreRequest(90, null, null)));
        assertEquals(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY, ex.getErrorCode());
    }

    @Test
    void updateScore_rejectsScoreOutOfRange() {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        ReviewScore score =
                score(council, currentUser, Innovation.builder().isScore(true).id("i1").build());

        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(
                        Optional.of(
                                CouncilInnovation.builder()
                                        .id("ci1")
                                        .council(council)
                                        .innovation(score.getInnovation())
                                        .build()));
        when(reviewScoreRepository.findById("s1")).thenReturn(Optional.of(score));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.updateScore(
                                        "c1",
                                        "i1",
                                        "s1",
                                        new CouncilScoreRequest(150, null, null)));
        assertEquals(ErrorCode.SCORE_OUT_OF_RANGE, ex.getErrorCode());
        verify(reviewScoreRepository, never()).save(any());
    }

    @Test
    void updateScore_rejectsWhenNotOwner() {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        User other =
                User.builder().id("u-other").personalId("other").fullName("Người khác").build();
        ReviewScore score =
                score(council, other, Innovation.builder().isScore(true).id("i1").build());
        prepareScoreFixture(council, score);

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.updateScore(
                                        "c1", "i1", "s1", new CouncilScoreRequest(90, null, null)));
        assertEquals(ErrorCode.SCORE_ACCESS_DENIED, ex.getErrorCode());
        assertEquals(70, score.getActualScore(), "Điểm không được thay đổi khi từ chối");
    }

    @Test
    void updateScore_ownerCanUpdate() {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        ReviewScore score =
                score(council, currentUser, Innovation.builder().isScore(true).id("i1").build());
        prepareScoreFixture(council, score);
        when(reviewScoreRepository.save(any(ReviewScore.class))).thenAnswer(i -> i.getArgument(0));

        var result =
                councilService.updateScore(
                        "c1",
                        "i1",
                        "s1",
                        new CouncilScoreRequest(
                                1, "KHONG_DAT", InnovationRoundTestFixtures.scoreContent(95)));

        assertEquals(95, score.getActualScore());
        assertEquals(95, result.actualScore());
        assertEquals("DAT", result.scoreLevel());
        assertEquals("Review", result.content().get("comment").asString());
        assertEquals("XUAT_SAC", result.content().get("rating").asString());
        assertEquals("Giải pháp mới", result.content().get("strengths").asString());
    }

    @Test
    void deleteScore_allowsOwner() {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        ReviewScore score =
                score(council, currentUser, Innovation.builder().isScore(true).id("i1").build());
        prepareScoreFixture(council, score);

        councilService.deleteScore("c1", "i1", "s1");
        verify(reviewScoreRepository).delete(score);
    }

    @Test
    void deleteScore_deniesSecretaryForOthersScore() {
        // only the owner may delete a score;
        // a secretary or chair can no longer remove other members' scores
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        User owner =
                User.builder().id("u-other").personalId("other").fullName("Người khác").build();
        ReviewScore score =
                score(council, owner, Innovation.builder().isScore(true).id("i1").build());
        prepareScoreFixture(council, score);

        AppException ex =
                assertThrows(
                        AppException.class, () -> councilService.deleteScore("c1", "i1", "s1"));
        assertEquals(ErrorCode.SCORE_ACCESS_DENIED, ex.getErrorCode());
        verify(reviewScoreRepository, never()).delete(any());
    }

    @Test
    void deleteScore_deniesPlainMemberForOthersScore() {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        User owner =
                User.builder().id("u-other").personalId("other").fullName("Người khác").build();
        ReviewScore score =
                score(council, owner, Innovation.builder().isScore(true).id("i1").build());
        prepareScoreFixture(council, score);

        AppException ex =
                assertThrows(
                        AppException.class, () -> councilService.deleteScore("c1", "i1", "s1"));
        assertEquals(ErrorCode.SCORE_ACCESS_DENIED, ex.getErrorCode());
        verify(reviewScoreRepository, never()).delete(any());
    }

    @Test
    void deleteScore_rejectsWhenCouncilCompleted() {
        when(councilRepository.findById("c1"))
                .thenReturn(
                        Optional.of(council(CouncilStatus.COMPLETED, ReviewCouncilLevelEnum.KHOA)));

        AppException ex =
                assertThrows(
                        AppException.class, () -> councilService.deleteScore("c1", "i1", "s1"));
        assertEquals(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY, ex.getErrorCode());
    }

    // ── T2.6: getInnovationScores ──────────────────────────────────────────────

    @Test
    void getScores_rejectsWhenInnovationNotAssigned() {
        when(councilRepository.findById("c1"))
                .thenReturn(
                        Optional.of(
                                council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA)));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(Optional.empty());

        AppException ex =
                assertThrows(
                        AppException.class, () -> councilService.getInnovationScores("c1", "i1"));
        assertEquals(ErrorCode.INNOVATION_NOT_ASSIGNED_TO_COUNCIL, ex.getErrorCode());
    }

    @Test
    void getScores_returnsScoresOfInnovation() {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        Innovation innovation =
                Innovation.builder().isScore(true).id("i1").innovationName("Sáng kiến A").build();
        ReviewScore score = score(council, currentUser, innovation);
        score.setActualScore(88);

        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(
                        Optional.of(
                                CouncilInnovation.builder()
                                        .id("ci1")
                                        .council(council)
                                        .council(council)
                                        .innovation(innovation)
                                        .build()));
        when(reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(List.of(score));

        var result = councilService.getInnovationScores("c1", "i1");

        assertEquals(1, result.size());
        assertEquals(88, result.getFirst().actualScore());
        assertEquals("Sáng kiến A", result.getFirst().innovationName());
    }

    // ── T2.7: soft delete ──────────────────────────────────────────────────────

    @Test
    void deleteCouncil_softDeletesToCancelled() {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        council.getCouncilMembers()
                .add(
                        CouncilMember.builder()
                                .id("cm-owner")
                                .council(council)
                                .user(currentUser)
                                .role(CouncilRole.UY_VIEN)
                                .build());
        council.getCouncilInnovations()
                .add(
                        CouncilInnovation.builder()
                                .id("ci1")
                                .council(council)
                                .innovation(Innovation.builder().isScore(true).id("i1").build())
                                .build());

        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(councilRepository.save(any(Council.class))).thenAnswer(i -> i.getArgument(0));
        when(councilMapper.toCouncilResponse(any(Council.class))).thenReturn(null);

        councilService.deleteCouncil("c1");

        assertEquals(
                CouncilStatus.CANCELLED,
                council.getStatus(),
                "Soft delete phải chuyển sang CANCELLED");
        assertEquals(1, council.getCouncilMembers().size(), "Thành viên phải được giữ nguyên");
        assertEquals(1, council.getCouncilInnovations().size(), "Phân công phải được giữ nguyên");
        verify(councilInnovationRepository, never()).delete(any());
        verify(reviewScoreRepository, never()).delete(any());
        verify(councilMemberRepository, never()).delete(any());
    }

    @Test
    void deleteCouncil_rejectsWhenCompleted() {
        when(councilRepository.findDetailById("c1"))
                .thenReturn(
                        Optional.of(council(CouncilStatus.COMPLETED, ReviewCouncilLevelEnum.KHOA)));

        AppException ex =
                assertThrows(AppException.class, () -> councilService.deleteCouncil("c1"));
        assertEquals(ErrorCode.COUNCIL_STATUS_TRANSITION_INVALID, ex.getErrorCode());
    }

    @Test
    void deleteCouncil_rejectsWhenAlreadyCancelled() {
        when(councilRepository.findDetailById("c1"))
                .thenReturn(
                        Optional.of(council(CouncilStatus.CANCELLED, ReviewCouncilLevelEnum.KHOA)));

        AppException ex =
                assertThrows(AppException.class, () -> councilService.deleteCouncil("c1"));
        assertEquals(ErrorCode.COUNCIL_STATUS_TRANSITION_INVALID, ex.getErrorCode());
    }

    // ── Hội đồng CANCELLED chặn mọi thao tác ghi ───────────────────────────────

    @Test
    void cancelledCouncil_blocksAssignmentsAndScoring() {
        when(councilRepository.findDetailById("c1"))
                .thenReturn(
                        Optional.of(council(CouncilStatus.CANCELLED, ReviewCouncilLevelEnum.KHOA)));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.addMember(
                                        "c1",
                                        new fit.iuh.innovation.dto.request.council
                                                .CouncilMemberCreateRequest(
                                                "u1", CouncilRole.UY_VIEN)));
        assertEquals(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY, ex.getErrorCode());
    }

    @Test
    void roles_usedByCouncilEndpoints_exist() {
        // Smoke: các hằng vai trò dùng trong @PreAuthorize phải tồn tại
        assertEquals("TV_HOI_DONG", PredefinedRole.TV_HOI_DONG);
        assertEquals("QUAN_TRI_VIEN_QLKH_HTQT", PredefinedRole.QUAN_TRI_VIEN_QLKH_HTQT);
        assertEquals(
                Set.of("CHU_TICH", "THU_KY", "UY_VIEN"),
                Set.of(
                        CouncilRole.CHU_TICH.name(),
                        CouncilRole.THU_KY.name(),
                        CouncilRole.UY_VIEN.name()));
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {false, true})
    void authorsAndCoauthorsMayUpdateTheirOwnScores(boolean coauthor) {
        var council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        var innovation = Innovation.builder().isScore(true).id("i1").build();
        if (coauthor)
            innovation.setCoInnovation(Set.of(CoInnovation.builder().user(currentUser).build()));
        else innovation.setUser(currentUser);
        var ownScore = score(council, currentUser, innovation);
        prepareScoreFixture(council, ownScore);
        when(reviewScoreRepository.save(any(ReviewScore.class))).thenAnswer(i -> i.getArgument(0));
        var request =
                new CouncilScoreRequest(90, null, InnovationRoundTestFixtures.scoreContent(90));
        var result = councilService.updateScore("c1", "i1", "s1", request);
        assertEquals(90, result.actualScore());
        verify(reviewScoreRepository).save(ownScore);
    }

    @Test
    void legacyOwnScoreCanBeOpenedWithoutInventingDetailedScores() {
        var council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        var innovation = Innovation.builder().isScore(true).id("i1").build();
        var ownScore = score(council, currentUser, innovation);
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(councilMemberRepository.findByCouncil_IdAndUser_Id("c1", currentUser.getId()))
                .thenReturn(Optional.of(ownScore.getCouncilMember()));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(
                        Optional.of(CouncilInnovation.builder().innovation(innovation).build()));
        when(reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(List.of(ownScore));
        var context = councilService.getScoringContext("c1", "i1");
        assertTrue(context.canScore());
        assertEquals(70, context.ownScore().actualScore());
        assertNull(context.ownScore().content());
        assertEquals(100, context.criteria().getFirst().maxScore());
    }

    @Test
    void completionCountsTheScoreOfAnAuthorSittingOnTheCouncil() {
        var council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        var author = User.builder().id("author").build();
        var innovation =
                Innovation.builder()
                        .isScore(true)
                        .id("i1")
                        .user(author)
                        .status(InnovationStatus.PENDING_KHOA_REVIEW)
                        .build();
        var self = score(council, author, innovation);
        self.setActualScore(100);
        var eligible = score(council, currentUser, innovation);
        eligible.setActualScore(79);
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_Id("c1"))
                .thenReturn(List.of(CouncilInnovation.builder().innovation(innovation).build()));
        when(reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(List.of(self, eligible));
        when(councilRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        councilService.completeCouncil("c1");
        assertEquals(CouncilStatus.COMPLETED, council.getStatus());
        // (100 + 79) / 2 = 89.5 ≥ 80: điểm của tác giả được tính như thành viên khác
        assertEquals(InnovationStatus.KHOA_APPROVED, innovation.getStatus());
    }

    @ParameterizedTest
    @CsvSource({"KHOA,80,KHOA_APPROVED", "KHOA,79,KHOA_REJECTED"})
    void completionAutomaticallyConcludesEveryLevel(
            ReviewCouncilLevelEnum level, int points, InnovationStatus expected) {
        var council = council(CouncilStatus.IN_PROGRESS, level);
        var pending =
                level == ReviewCouncilLevelEnum.KHOA
                        ? InnovationStatus.PENDING_KHOA_REVIEW
                        : InnovationStatus.PENDING_TRUONG_REVIEW;
        var innovation = Innovation.builder().isScore(true).id("i1").status(pending).build();
        var submitted = score(council, currentUser, innovation);
        submitted.setActualScore(points);
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_Id("c1"))
                .thenReturn(List.of(CouncilInnovation.builder().innovation(innovation).build()));
        when(reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(List.of(submitted));
        when(councilRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        councilService.completeCouncil("c1");
        assertEquals(expected, innovation.getStatus());
        assertEquals(CouncilStatus.COMPLETED, council.getStatus());
        verify(innovationRepository).save(innovation);
    }

    @Test
    void approvedSchoolResultCannotBePublishedDuringScoring() {
        AppException error =
                assertThrows(
                        AppException.class, () -> councilService.publishInnovation("c1", "i1"));
        assertEquals(ErrorCode.INVALID_INNOVATION_STATUS, error.getErrorCode());
        verifyNoInteractions(innovationRepository, reviewScoreRepository);
    }

    @Test
    void assignmentCannotLockASubmissionBeforeScoringStarts() {
        var council = council(CouncilStatus.NEW, ReviewCouncilLevelEnum.KHOA);
        council.setInnovationRound(InnovationRoundTestFixtures.accepting());
        var innovation =
                Innovation.builder()
                        .isScore(true)
                        .id("i1")
                        .status(InnovationStatus.SUBMITTED)
                        .innovationRound(council.getInnovationRound())
                        .build();
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(innovationRepository.findAllById(List.of("i1"))).thenReturn(List.of(innovation));
        assertEquals(
                ErrorCode.SCORING_WINDOW_CLOSED,
                assertThrows(
                                AppException.class,
                                () ->
                                        councilService.assignInnovationsToCouncil(
                                                "c1",
                                                new CouncilAssignInnovationRequest(List.of("i1"))))
                        .getErrorCode());
        assertEquals(InnovationStatus.SUBMITTED, innovation.getStatus());
        verify(councilInnovationRepository, never()).saveAll(any());
    }

    // ── Faculty result settles automatically ────────────────────────────────────

    private Innovation pendingInnovation(String id) {
        return Innovation.builder()
                .id(id)
                .isScore(true)
                .status(InnovationStatus.PENDING_KHOA_REVIEW)
                .user(User.builder().id("author").personalId("author").build())
                .build();
    }

    private ReviewScore given(CouncilMember member, Innovation innovation, int total) {
        return ReviewScore.builder()
                .id("s-" + member.getId())
                .councilMember(member)
                .innovation(innovation)
                .actualScore(total)
                .build();
    }

    private Council councilWithTwoMembers(java.util.Date endDate) {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        council.setEndDate(endDate);
        council.getCouncilMembers().add(member(council, currentUser, CouncilRole.CHU_TICH));
        council.getCouncilMembers()
                .add(
                        member(
                                council,
                                User.builder().id("u-2").personalId("p2").build(),
                                CouncilRole.UY_VIEN));
        return council;
    }

    private CouncilMember memberOf(Council council, boolean me) {
        return council.getCouncilMembers().stream()
                .filter(m -> (m.getUser() == currentUser) == me)
                .findFirst()
                .orElseThrow();
    }

    private static java.util.Date daysFromToday(int days) {
        return java.util.Date.from(
                fit.iuh.innovation.service.innovation.support.InnovationSchedule.today()
                        .plusDays(days)
                        .atStartOfDay(java.time.ZoneOffset.UTC)
                        .toInstant());
    }

    private void prepareScoring(
            Council council, Innovation innovation, int otherScore, int myScore) {
        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(innovationRepository.findById(innovation.getId())).thenReturn(Optional.of(innovation));
        when(councilInnovationRepository.existsByCouncil_IdAndInnovation_Id(
                        "c1", innovation.getId()))
                .thenReturn(true);
        when(councilMemberRepository.findByCouncil_IdAndUser_Id("c1", currentUser.getId()))
                .thenReturn(Optional.of(memberOf(council, true)));
        when(reviewScoreRepository.save(any(ReviewScore.class))).thenAnswer(i -> i.getArgument(0));
        when(reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id(
                        "c1", innovation.getId()))
                .thenReturn(
                        List.of(
                                given(memberOf(council, false), innovation, otherScore),
                                given(memberOf(council, true), innovation, myScore)));
    }

    @Test
    void lastPassingScoreApprovesAtFacultyRightAway() {
        Council council = councilWithTwoMembers(daysFromToday(1));
        Innovation innovation = pendingInnovation("i1");
        prepareScoring(council, innovation, 80, 90);

        councilService.scoreInnovation(
                "c1",
                "i1",
                new CouncilScoreRequest(90, null, InnovationRoundTestFixtures.scoreContent(90)));

        assertEquals(InnovationStatus.KHOA_APPROVED, innovation.getStatus());
    }

    @Test
    void allScoredButBelowPassingWaitsForTheDeadline() {
        Council council = councilWithTwoMembers(daysFromToday(1));
        Innovation innovation = pendingInnovation("i1");
        prepareScoring(council, innovation, 60, 70);

        councilService.scoreInnovation(
                "c1",
                "i1",
                new CouncilScoreRequest(70, null, InnovationRoundTestFixtures.scoreContent(70)));

        assertEquals(InnovationStatus.PENDING_KHOA_REVIEW, innovation.getStatus());
    }

    @Test
    void expiredFacultyCouncilPassesOnlyFullyScoredIdeas() {
        Council council = councilWithTwoMembers(daysFromToday(-1));
        var me = memberOf(council, true);
        var other = memberOf(council, false);
        Innovation passed = pendingInnovation("pass"),
                failed = pendingInnovation("fail"),
                missing = pendingInnovation("missing"),
                unscored = pendingInnovation("none");
        when(councilRepository.findByReviewCouncilLevelEnum(ReviewCouncilLevelEnum.KHOA))
                .thenReturn(List.of(council));
        when(councilInnovationRepository.findByCouncil_Id("c1"))
                .thenReturn(
                        List.of(
                                CouncilInnovation.builder()
                                        .council(council)
                                        .innovation(passed)
                                        .build(),
                                CouncilInnovation.builder()
                                        .council(council)
                                        .innovation(failed)
                                        .build(),
                                CouncilInnovation.builder()
                                        .council(council)
                                        .innovation(missing)
                                        .build(),
                                CouncilInnovation.builder()
                                        .council(council)
                                        .innovation(unscored)
                                        .build()));
        when(reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id("c1", "pass"))
                .thenReturn(List.of(given(me, passed, 85), given(other, passed, 90)));
        when(reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id("c1", "fail"))
                .thenReturn(List.of(given(me, failed, 79), given(other, failed, 70)));
        when(reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id("c1", "missing"))
                .thenReturn(List.of(given(other, missing, 100)));
        when(reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id("c1", "none"))
                .thenReturn(List.of());

        assertEquals(
                4,
                councilService.concludeExpiredKhoaCouncils(
                        fit.iuh.innovation.service.innovation.support.InnovationSchedule.today()));

        assertEquals(InnovationStatus.KHOA_APPROVED, passed.getStatus());
        assertEquals(InnovationStatus.KHOA_REJECTED, failed.getStatus());
        assertEquals(
                InnovationStatus.KHOA_REJECTED,
                missing.getStatus(),
                "thiếu phiếu thì không thông qua dù phiếu có 100 điểm");
        assertEquals(InnovationStatus.KHOA_REJECTED, unscored.getStatus());
        assertEquals(CouncilStatus.COMPLETED, council.getStatus());
    }

    @Test
    @SuppressWarnings("unchecked")
    void remindsMembersWithMissingSheetsTwoDaysBeforeDeadline() {
        Council council = councilWithTwoMembers(daysFromToday(2));
        council.setCreatedBy("QLK001");
        var me = memberOf(council, true);
        Innovation idea = pendingInnovation("i1");
        when(councilRepository.findByReviewCouncilLevelEnum(ReviewCouncilLevelEnum.KHOA))
                .thenReturn(List.of(council));
        when(councilInnovationRepository.findByCouncil_Id("c1"))
                .thenReturn(
                        List.of(
                                CouncilInnovation.builder()
                                        .council(council)
                                        .innovation(idea)
                                        .build()));
        when(reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(List.of(given(me, idea, 90)));
        when(userRepository.findByPersonalId("QLK001"))
                .thenReturn(Optional.of(User.builder().id("u-qlk").personalId("QLK001").build()));

        var today = fit.iuh.innovation.service.innovation.support.InnovationSchedule.today();
        councilService.remindMissingScores(today);
        councilService.remindMissingScores(today);

        var sent = org.mockito.ArgumentCaptor.forClass(java.util.Collection.class);
        verify(notifications, times(2)).send(sent.capture());
        var first =
                List.copyOf(
                        (java.util.Collection<
                                        fit.iuh.notification.service.NotificationService.Message>)
                                sent.getAllValues().get(0));
        var second =
                List.copyOf(
                        (java.util.Collection<
                                        fit.iuh.notification.service.NotificationService.Message>)
                                sent.getAllValues().get(1));
        assertEquals(
                java.util.Set.of("u-2", "u-qlk"),
                first.stream()
                        .map(fit.iuh.notification.service.NotificationService.Message::userId)
                        .collect(java.util.stream.Collectors.toSet()),
                "chỉ người còn thiếu phiếu và người tạo hội đồng");
        assertTrue(
                first.stream()
                        .allMatch(
                                m ->
                                        m.type()
                                                        == fit.iuh.notification.entity.Notification
                                                                .Type.SCORING_DEADLINE_SOON
                                                && "/councils/c1".equals(m.link())));
        assertEquals(
                first.stream()
                        .map(fit.iuh.notification.service.NotificationService.Message::dedupKey)
                        .toList(),
                second.stream()
                        .map(fit.iuh.notification.service.NotificationService.Message::dedupKey)
                        .toList(),
                "cùng key → hệ thống chỉ gửi một lần");
    }

    @Test
    @SuppressWarnings("unchecked")
    void remindsPendingDeviationsBeforeDeadline() {
        Council council = councilWithTwoMembers(daysFromToday(2));
        council.setCreatedBy("QLK001");
        var me = memberOf(council, true);
        var other = memberOf(council, false);
        Innovation idea = pendingInnovation("i1");
        var mine = given(me, idea, 50);
        mine.setDeviationStatus(ReviewScore.DeviationStatus.RESCORE_REQUESTED);
        var theirs = given(other, idea, 95);
        theirs.setDeviationStatus(ReviewScore.DeviationStatus.FLAGGED);
        when(councilRepository.findByReviewCouncilLevelEnum(ReviewCouncilLevelEnum.KHOA))
                .thenReturn(List.of(council));
        when(councilInnovationRepository.findByCouncil_Id("c1"))
                .thenReturn(
                        List.of(
                                CouncilInnovation.builder()
                                        .council(council)
                                        .innovation(idea)
                                        .build()));
        when(reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(List.of(mine, theirs));
        when(userRepository.findByPersonalId("QLK001"))
                .thenReturn(Optional.of(User.builder().id("u-qlk").personalId("QLK001").build()));

        councilService.remindMissingScores(
                fit.iuh.innovation.service.innovation.support.InnovationSchedule.today());

        var sent = org.mockito.ArgumentCaptor.forClass(java.util.Collection.class);
        verify(notifications).send(sent.capture());
        var messages =
                List.copyOf(
                        (java.util.Collection<
                                        fit.iuh.notification.service.NotificationService.Message>)
                                sent.getValue());
        assertEquals(
                2,
                messages.size(),
                "đủ phiếu nên không nhắc thiếu phiếu; chỉ nhắc chấm lại và phiếu lệch");
        var toMe =
                messages.stream().filter(m -> "u-me".equals(m.userId())).findFirst().orElseThrow();
        assertTrue(toMe.content().contains("chấm lại 1 sáng kiến"), toMe.content());
        assertTrue(toMe.dedupKey().startsWith("deviation-due:c1:u-me:"));
        var toCreator =
                messages.stream().filter(m -> "u-qlk".equals(m.userId())).findFirst().orElseThrow();
        assertTrue(toCreator.content().contains("2 phiếu lệch chưa xử lý"), toCreator.content());
        assertTrue(toCreator.dedupKey().startsWith("deviation-due:c1:creator:"));
    }

    @Test
    void acceptedDeviationSurvivesAnotherSheetBeingDeleted() {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        Innovation idea = Innovation.builder().isScore(true).id("i1").build();
        ReviewScore mine = score(council, currentUser, idea);
        var other =
                member(
                        council,
                        User.builder().id("u-2").personalId("p2").build(),
                        CouncilRole.UY_VIEN);
        council.getCouncilMembers().add(other);
        var accepted = given(other, idea, 40);
        accepted.setDeviationStatus(ReviewScore.DeviationStatus.ACCEPTED);
        accepted.setDeviationValue(-45.0);
        prepareScoreFixture(council, mine);
        when(reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(List.of(accepted));

        councilService.deleteScore("c1", "i1", "s1");

        assertEquals(
                ReviewScore.DeviationStatus.ACCEPTED,
                accepted.getDeviationStatus(),
                "quyết định chấp nhận không bị xoá khi thiếu phiếu tạm thời");
        assertEquals(-45.0, accepted.getDeviationValue());
    }

    @Test
    void innovationListCountsPendingDeviations() {
        Council council = councilWithTwoMembers(daysFromToday(3));
        Innovation idea = pendingInnovation("i1");
        var ci = CouncilInnovation.builder().id("ci1").council(council).innovation(idea).build();
        var flagged = given(memberOf(council, false), idea, 40);
        flagged.setDeviationStatus(ReviewScore.DeviationStatus.FLAGGED);
        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.searchByCouncilId(eq("c1"), any(), any(), any()))
                .thenReturn(new org.springframework.data.domain.PageImpl<>(List.of(ci)));
        when(councilMapper.toCouncilInnovationResponse(ci))
                .thenReturn(
                        new fit.iuh.innovation.dto.response.council.CouncilInnovationResponse(
                                "ci1",
                                "i1",
                                "SK",
                                InnovationStatus.PENDING_KHOA_REVIEW,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                null,
                                true,
                                0));
        when(reviewScoreRepository.findByCouncilMember_Council_Id("c1"))
                .thenReturn(List.of(given(memberOf(council, true), idea, 90), flagged));

        var page =
                councilService.getCouncilInnovations(
                        "c1", org.springframework.data.domain.PageRequest.of(0, 10), null, null);

        assertEquals(1, page.getContent().getFirst().pendingDeviations());
        assertEquals(2L, page.getContent().getFirst().scoreCount());
    }

    @Test
    void noReminderWhenDeadlineIsFarAway() {
        Council council = councilWithTwoMembers(daysFromToday(5));
        lenient()
                .when(councilRepository.findByReviewCouncilLevelEnum(ReviewCouncilLevelEnum.KHOA))
                .thenReturn(List.of(council));
        council.getInnovationRound()
                .getInnovationPhases()
                .forEach(p -> p.setEndDate(daysFromToday(9)));
        councilService.remindMissingScores(
                fit.iuh.innovation.service.innovation.support.InnovationSchedule.today());
        verify(notifications, never()).send(any());
    }

    @Test
    void runningFacultyCouncilIsLeftAlone() {
        Council council = councilWithTwoMembers(daysFromToday(1));
        when(councilRepository.findByReviewCouncilLevelEnum(ReviewCouncilLevelEnum.KHOA))
                .thenReturn(List.of(council));

        assertEquals(
                0,
                councilService.concludeExpiredKhoaCouncils(
                        fit.iuh.innovation.service.innovation.support.InnovationSchedule.today()));
        assertEquals(CouncilStatus.IN_PROGRESS, council.getStatus());
    }

    @Test
    void closingCouncilSkipsInnovationsAlreadyApproved() {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        Innovation approved = pendingInnovation("i1");
        approved.setStatus(InnovationStatus.KHOA_APPROVED);
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_Id("c1"))
                .thenReturn(
                        List.of(
                                CouncilInnovation.builder()
                                        .council(council)
                                        .innovation(approved)
                                        .build()));

        councilService.completeCouncil("c1");

        assertEquals(CouncilStatus.COMPLETED, council.getStatus());
        assertEquals(InnovationStatus.KHOA_APPROVED, approved.getStatus());
    }
}
