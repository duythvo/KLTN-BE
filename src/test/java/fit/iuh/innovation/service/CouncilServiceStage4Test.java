package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.dto.request.council.*;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.entity.enums.CouncilRole;
import fit.iuh.innovation.entity.enums.CouncilStatus;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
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
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.Role;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Giai đoạn 4: bù coverage các nhánh lỗi chưa có test (1014, 1016, 1018, 1019, 1023-1028, 1044) +
 * bảng case đầy đủ cho state machine CouncilStatus.
 */
@ExtendWith(MockitoExtension.class)
class CouncilServiceStage4Test {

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
                        .id("u-admin")
                        .personalId("admin")
                        .fullName("Admin")
                        .roles(Set.of(Role.builder().name(PredefinedRole.ADMIN_ROLE).build()))
                        .build();
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new fit.iuh.innovation.support.UserRolesAuthentication(
                                "admin",
                                () -> userRepository.findByPersonalId("admin").orElse(null)));
        lenient()
                .when(userRepository.findByPersonalId("admin"))
                .thenReturn(Optional.of(currentUser));
    }

    // ── Helpers ────────────────────────────────────────────────────────────────

    private Department dept(String id) {
        return Department.builder().id(id).departmentName("Khoa " + id).build();
    }

    private Council council(String id, CouncilStatus status, ReviewCouncilLevelEnum level) {
        return Council.builder()
                .id(id)
                .code("HD-4-01")
                .name("Hội đồng GĐ4")
                .status(status)
                .reviewCouncilLevelEnum(level)
                .councilMembers(new HashSet<>())
                .councilInnovations(new HashSet<>())
                .build();
    }

    private static final long DAY = 86_400_000L;

    /** Đợt đang mở, có giai đoạn chấm cấp Khoa và cấp Trường bao quanh hôm nay (±10 ngày). */
    private InnovationRound openRound() {
        InnovationRound round =
                InnovationRound.builder()
                        .id("round-1")
                        .name("Đợt 1")
                        .startDate(new Date(System.currentTimeMillis() - 30 * DAY))
                        .endDate(new Date(System.currentTimeMillis() + 30 * DAY))
                        .innovationRoundStatus(InnovationRoundStatus.ACTIVE)
                        .build();
        var today = fit.iuh.innovation.service.innovation.support.InnovationSchedule.today();
        round.setInnovationPhases(
                new HashSet<>(
                        List.of(
                                InnovationRoundTestFixtures.phase(
                                        PhaseTypeEnum.SUBMISSION,
                                        1,
                                        today.minusDays(25),
                                        today.minusDays(11),
                                        null),
                                InnovationRoundTestFixtures.phase(
                                        PhaseTypeEnum.SCORING,
                                        2,
                                        today.minusDays(10),
                                        today.plusDays(10),
                                        ReviewCouncilLevelEnum.KHOA),
                                InnovationRoundTestFixtures.phase(
                                        PhaseTypeEnum.SCORING,
                                        3,
                                        today.plusDays(11),
                                        today.plusDays(20),
                                        ReviewCouncilLevelEnum.TRUONG),
                                InnovationRoundTestFixtures.phase(
                                        PhaseTypeEnum.ANNOUNCEMENT,
                                        4,
                                        today.plusDays(21),
                                        today.plusDays(25),
                                        null))));
        return round;
    }

    /** Đợt đang ở giai đoạn chấm cấp Trường (HĐ Trường chỉ lập trong giai đoạn này). */
    private InnovationRound schoolScoringRound() {
        InnovationRound round = openRound();
        var today = fit.iuh.innovation.service.innovation.support.InnovationSchedule.today();
        round.setInnovationPhases(
                new HashSet<>(
                        List.of(
                                InnovationRoundTestFixtures.phase(
                                        PhaseTypeEnum.SUBMISSION,
                                        1,
                                        today.minusDays(25),
                                        today.minusDays(16),
                                        null),
                                InnovationRoundTestFixtures.phase(
                                        PhaseTypeEnum.SCORING,
                                        2,
                                        today.minusDays(15),
                                        today.minusDays(6),
                                        ReviewCouncilLevelEnum.KHOA),
                                InnovationRoundTestFixtures.phase(
                                        PhaseTypeEnum.SCORING,
                                        3,
                                        today.minusDays(5),
                                        today.plusDays(10),
                                        ReviewCouncilLevelEnum.TRUONG),
                                InnovationRoundTestFixtures.phase(
                                        PhaseTypeEnum.ANNOUNCEMENT,
                                        4,
                                        today.plusDays(11),
                                        today.plusDays(25),
                                        null))));
        return round;
    }

    private InnovationPhase scoringPhase(ReviewCouncilLevelEnum level, int fromDays, int toDays) {
        return InnovationPhase.builder()
                .id("phase-" + level)
                .phaseType(PhaseTypeEnum.SCORING)
                .reviewCouncilLevel(level)
                .startDate(new Date(System.currentTimeMillis() + fromDays * DAY))
                .endDate(new Date(System.currentTimeMillis() + toDays * DAY))
                .build();
    }

    private List<CouncilMemberCreateRequest> validMembers() {
        return List.of(
                new CouncilMemberCreateRequest("m1", CouncilRole.CHU_TICH),
                new CouncilMemberCreateRequest("m2", CouncilRole.THU_KY),
                new CouncilMemberCreateRequest("m3", CouncilRole.UY_VIEN));
    }

    private User councilUser(String id, Department department, String roleName) {
        return User.builder()
                .id(id)
                .personalId("pid-" + id)
                .fullName("User " + id)
                .department(department)
                // thành viên hội đồng phải là giảng viên (CouncilEligibility)
                .roles(
                        java.util.stream.Stream.of(PredefinedRole.GIANG_VIEN, roleName)
                                .distinct()
                                .map(n -> Role.builder().name(n).build())
                                .collect(java.util.stream.Collectors.toSet()))
                .build();
    }

    @ParameterizedTest
    @ValueSource(strings = {"COUNCIL", "INNOVATION"})
    void assignmentRequiresBothCouncilAndInnovationToHaveARound(String missing) {
        var council = council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        council.setInnovationRound("COUNCIL".equals(missing) ? null : openRound());
        var innovation =
                Innovation.builder()
                        .isScore(true)
                        .id("i1")
                        .status(InnovationStatus.SUBMITTED)
                        .innovationRound("INNOVATION".equals(missing) ? null : openRound())
                        .build();
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(innovationRepository.findAllById(List.of("i1"))).thenReturn(List.of(innovation));
        assertEquals(
                ErrorCode.INVALID_INNOVATION_ROUND,
                assertThrows(
                                AppException.class,
                                () ->
                                        councilService.assignInnovationsToCouncil(
                                                "c1",
                                                new CouncilAssignInnovationRequest(List.of("i1"))))
                        .getErrorCode());
        verify(councilInnovationRepository, never()).saveAll(any());
        assertEquals(InnovationStatus.SUBMITTED, innovation.getStatus());
    }

    // ── T4.2: Bảng case state machine qua updateCouncil ───────────────────────

    @Test
    void stateMatrix_updateCouncil_allFromToCombinations() {
        record Case(CouncilStatus from, CouncilStatus to, boolean allowed, ErrorCode expected) {}
        List<Case> cases =
                List.of(
                        // from = NEW
                        new Case(CouncilStatus.NEW, CouncilStatus.IN_PROGRESS, true, null),
                        new Case(CouncilStatus.NEW, CouncilStatus.CANCELLED, true, null),
                        new Case(
                                CouncilStatus.NEW,
                                CouncilStatus.COMPLETED,
                                false,
                                ErrorCode.COUNCIL_STATUS_TRANSITION_INVALID),
                        // from = IN_PROGRESS
                        new Case(CouncilStatus.IN_PROGRESS, CouncilStatus.COMPLETED, true, null),
                        new Case(CouncilStatus.IN_PROGRESS, CouncilStatus.CANCELLED, true, null),
                        new Case(CouncilStatus.IN_PROGRESS, CouncilStatus.NEW, true, null),
                        // from = COMPLETED (terminal → chặn trước khi xét transition)
                        new Case(
                                CouncilStatus.COMPLETED,
                                CouncilStatus.NEW,
                                false,
                                ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY),
                        new Case(
                                CouncilStatus.COMPLETED,
                                CouncilStatus.IN_PROGRESS,
                                false,
                                ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY),
                        new Case(
                                CouncilStatus.COMPLETED,
                                CouncilStatus.CANCELLED,
                                false,
                                ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY),
                        // from = CANCELLED (terminal)
                        new Case(
                                CouncilStatus.CANCELLED,
                                CouncilStatus.NEW,
                                false,
                                ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY),
                        new Case(
                                CouncilStatus.CANCELLED,
                                CouncilStatus.IN_PROGRESS,
                                false,
                                ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY),
                        new Case(
                                CouncilStatus.CANCELLED,
                                CouncilStatus.COMPLETED,
                                false,
                                ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY));

        for (Case c : cases) {
            Council council =
                    council("c-" + c.from() + "-" + c.to(), c.from(), ReviewCouncilLevelEnum.KHOA);
            when(councilRepository.findDetailById(council.getId()))
                    .thenReturn(Optional.of(council));

            if (c.allowed()) {
                if (c.to() == CouncilStatus.COMPLETED) {
                    council.setInnovationRound(
                            InnovationRoundTestFixtures.scoring(ReviewCouncilLevelEnum.KHOA));
                    var innovation =
                            Innovation.builder()
                                    .isScore(true)
                                    .id("matrix-i")
                                    .status(InnovationStatus.PENDING_KHOA_REVIEW)
                                    .build();
                    var cm =
                            CouncilMember.builder()
                                    .id("matrix-cm")
                                    .council(council)
                                    .user(currentUser)
                                    .build();
                    council.getCouncilMembers().add(cm);
                    when(councilInnovationRepository.findByCouncil_Id(council.getId()))
                            .thenReturn(
                                    List.of(
                                            CouncilInnovation.builder()
                                                    .innovation(innovation)
                                                    .build()));
                    when(reviewScoreRepository.findByCouncilMember_Council_IdAndInnovation_Id(
                                    council.getId(), innovation.getId()))
                            .thenReturn(
                                    List.of(
                                            ReviewScore.builder()
                                                    .councilMember(cm)
                                                    .actualScore(80)
                                                    .build()));
                }
                when(councilRepository.save(any(Council.class))).thenAnswer(i -> i.getArgument(0));
                when(councilMapper.toCouncilResponse(any(Council.class))).thenReturn(null);

                councilService.updateCouncil(
                        council.getId(), new CouncilUpdateRequest(null, null, c.to()));
                assertEquals(
                        c.to(), council.getStatus(), c.from() + " → " + c.to() + " phải được phép");
            } else {
                AppException ex =
                        assertThrows(
                                AppException.class,
                                () ->
                                        councilService.updateCouncil(
                                                council.getId(),
                                                new CouncilUpdateRequest(null, null, c.to())),
                                c.from() + " → " + c.to() + " phải bị chặn");
                assertEquals(
                        c.expected(), ex.getErrorCode(), c.from() + " → " + c.to() + " sai mã lỗi");
                assertEquals(
                        c.from(),
                        council.getStatus(),
                        "trạng thái không được thay đổi khi bị chặn");
            }
        }
    }

    @Test
    void stateMatrix_deleteCouncil_softDeleteRules() {
        // NEW / IN_PROGRESS → được hủy
        for (CouncilStatus from : List.of(CouncilStatus.NEW, CouncilStatus.IN_PROGRESS)) {
            Council council = council("del-" + from, from, ReviewCouncilLevelEnum.KHOA);
            when(councilRepository.findDetailById(council.getId()))
                    .thenReturn(Optional.of(council));
            when(councilRepository.save(any(Council.class))).thenAnswer(i -> i.getArgument(0));
            when(councilMapper.toCouncilResponse(any(Council.class))).thenReturn(null);

            councilService.deleteCouncil(council.getId());

            assertEquals(CouncilStatus.CANCELLED, council.getStatus());
            verify(councilRepository, never()).delete(any(Council.class));
        }

        // COMPLETED / CANCELLED → chặn
        for (CouncilStatus from : List.of(CouncilStatus.COMPLETED, CouncilStatus.CANCELLED)) {
            Council council = council("del-" + from, from, ReviewCouncilLevelEnum.KHOA);
            when(councilRepository.findDetailById(council.getId()))
                    .thenReturn(Optional.of(council));

            AppException ex =
                    assertThrows(
                            AppException.class,
                            () -> councilService.deleteCouncil(council.getId()));

            assertEquals(ErrorCode.COUNCIL_STATUS_TRANSITION_INVALID, ex.getErrorCode());
            assertEquals(from, council.getStatus());
        }
    }

    // ── T4.1: Bù coverage mã lỗi chưa có test ─────────────────────────────────

    @Test
    void getCouncil_throwsWhenNotFound() {
        when(councilRepository.findDetailById("nope")).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class, () -> councilService.getCouncil("nope"));

        assertEquals(ErrorCode.COUNCIL_NOT_EXISTED, ex.getErrorCode());
    }

    @Test
    void createDepartmentCouncil_rejectsDuplicateMemberInRequest() {
        when(departmentRepository.findById("d1")).thenReturn(Optional.of(dept("d1")));
        when(innovationRoundRepository.findById("round-1")).thenReturn(Optional.of(openRound()));
        User m1 = councilUser("u1", dept("d1"), PredefinedRole.TV_HOI_DONG);
        User m2 = councilUser("u2", dept("d1"), PredefinedRole.TV_HOI_DONG);
        when(userRepository.findById("u1")).thenReturn(Optional.of(m1));
        when(userRepository.findById("u2")).thenReturn(Optional.of(m2));

        CouncilCreateRequest request =
                new CouncilCreateRequest(
                        null,
                        "HĐ mới",
                        null,
                        ReviewCouncilLevelEnum.KHOA,
                        "d1",
                        "round-1",
                        List.of(
                                new CouncilMemberCreateRequest("u1", CouncilRole.CHU_TICH),
                                new CouncilMemberCreateRequest("u2", CouncilRole.THU_KY),
                                new CouncilMemberCreateRequest("u1", CouncilRole.UY_VIEN)));

        AppException ex =
                assertThrows(
                        AppException.class, () -> councilService.createDepartmentCouncil(request));

        assertEquals(ErrorCode.DUPLICATE_COUNCIL_MEMBER, ex.getErrorCode());
        verify(councilRepository, never()).saveAndFlush(any(Council.class));
    }

    @Test
    void createDepartmentCouncil_rejectsMissingCommitteeRoles() {
        when(departmentRepository.findById("d1")).thenReturn(Optional.of(dept("d1")));
        when(innovationRoundRepository.findById("round-1")).thenReturn(Optional.of(openRound()));

        CouncilCreateRequest request =
                new CouncilCreateRequest(
                        null,
                        "HĐ mới",
                        null,
                        ReviewCouncilLevelEnum.KHOA,
                        "d1",
                        "round-1",
                        List.of(
                                new CouncilMemberCreateRequest("u1", CouncilRole.CHU_TICH),
                                new CouncilMemberCreateRequest("u2", CouncilRole.THU_KY),
                                new CouncilMemberCreateRequest("u3", CouncilRole.THU_KY)));

        AppException ex =
                assertThrows(
                        AppException.class, () -> councilService.createDepartmentCouncil(request));

        assertEquals(ErrorCode.COUNCIL_MEMBER_INVALID, ex.getErrorCode());
    }

    @Test
    void createDepartmentCouncil_rejectsTakenCode() {
        when(departmentRepository.findById("d1")).thenReturn(Optional.of(dept("d1")));
        when(innovationRoundRepository.findById("round-1")).thenReturn(Optional.of(openRound()));
        when(councilRepository.existsByCode("HD-DA-TON-TAI")).thenReturn(true);

        CouncilCreateRequest request =
                new CouncilCreateRequest(
                        "HD-DA-TON-TAI",
                        "HĐ mới",
                        null,
                        ReviewCouncilLevelEnum.KHOA,
                        "d1",
                        "round-1",
                        validMembers());

        AppException ex =
                assertThrows(
                        AppException.class, () -> councilService.createDepartmentCouncil(request));

        assertEquals(ErrorCode.COUNCIL_CODE_EXISTED, ex.getErrorCode());
    }

    @Test
    void createDepartmentCouncil_throwsWhenRoundNotFound() {
        when(departmentRepository.findById("d1")).thenReturn(Optional.of(dept("d1")));
        when(innovationRoundRepository.findById("round-x")).thenReturn(Optional.empty());

        CouncilCreateRequest request =
                new CouncilCreateRequest(
                        null,
                        "HĐ mới",
                        null,
                        ReviewCouncilLevelEnum.KHOA,
                        "d1",
                        "round-x",
                        validMembers());

        AppException ex =
                assertThrows(
                        AppException.class, () -> councilService.createDepartmentCouncil(request));

        assertEquals(ErrorCode.INNOVATION_ROUND_NOT_FOUND, ex.getErrorCode());
    }

    // ── Rủi ro: khởi tạo HĐ cũng phải qua validateMemberEligibility ───────────

    @Test
    void createDepartmentCouncil_rejectsMemberFromOtherDepartment() {
        Department d1 = dept("d1");
        Department d2 = dept("d2");
        when(departmentRepository.findById("d1")).thenReturn(Optional.of(d1));
        when(innovationRoundRepository.findById("round-1")).thenReturn(Optional.of(openRound()));
        when(userRepository.findById("u1"))
                .thenReturn(Optional.of(councilUser("u1", d1, PredefinedRole.TV_HOI_DONG)));
        when(userRepository.findById("u2"))
                .thenReturn(Optional.of(councilUser("u2", d1, PredefinedRole.TV_HOI_DONG)));
        when(userRepository.findById("u3"))
                .thenReturn(Optional.of(councilUser("u3", d2, PredefinedRole.TV_HOI_DONG)));

        CouncilCreateRequest request =
                new CouncilCreateRequest(
                        null,
                        "HĐ mới",
                        null,
                        ReviewCouncilLevelEnum.KHOA,
                        "d1",
                        "round-1",
                        List.of(
                                new CouncilMemberCreateRequest("u1", CouncilRole.CHU_TICH),
                                new CouncilMemberCreateRequest("u2", CouncilRole.THU_KY),
                                new CouncilMemberCreateRequest("u3", CouncilRole.UY_VIEN)));

        AppException ex =
                assertThrows(
                        AppException.class, () -> councilService.createDepartmentCouncil(request));

        assertEquals(ErrorCode.COUNCIL_MEMBER_DEPARTMENT_MISMATCH, ex.getErrorCode());
        verify(councilRepository, never()).saveAndFlush(any(Council.class));
    }

    /** Nới lỏng: user hợp lệ KHÔNG có role hội đồng vẫn được đưa vào HĐ; global role giữ nguyên. */
    @Test
    void createDepartmentCouncil_acceptsMemberWithoutCouncilRole() {
        Department d1 = dept("d1");
        when(departmentRepository.findById("d1")).thenReturn(Optional.of(d1));
        when(innovationRoundRepository.findById("round-1")).thenReturn(Optional.of(openRound()));
        when(userRepository.findById("u1"))
                .thenReturn(Optional.of(councilUser("u1", d1, PredefinedRole.TV_HOI_DONG)));
        when(userRepository.findById("u2"))
                .thenReturn(Optional.of(councilUser("u2", d1, PredefinedRole.TV_HOI_DONG)));

        CouncilCreateRequest request =
                new CouncilCreateRequest(
                        null,
                        "HĐ mới",
                        null,
                        ReviewCouncilLevelEnum.KHOA,
                        "d1",
                        "round-1",
                        List.of(
                                new CouncilMemberCreateRequest("u1", CouncilRole.CHU_TICH),
                                new CouncilMemberCreateRequest("u2", CouncilRole.THU_KY),
                                new CouncilMemberCreateRequest("u3", CouncilRole.UY_VIEN)));

        when(councilRepository.saveAndFlush(any(Council.class))).thenAnswer(i -> i.getArgument(0));
        User plainUser = councilUser("u3", d1, PredefinedRole.GIANG_VIEN);
        when(userRepository.findById("u3")).thenReturn(Optional.of(plainUser));

        councilService.createDepartmentCouncil(request);

        ArgumentCaptor<Council> captor = ArgumentCaptor.forClass(Council.class);
        verify(councilRepository).saveAndFlush(captor.capture());
        assertTrue(
                captor.getValue().getCouncilMembers().stream()
                        .anyMatch(
                                m ->
                                        m.getUser() == plainUser
                                                && m.getRole() == CouncilRole.UY_VIEN));
        assertEquals(
                Set.of(PredefinedRole.GIANG_VIEN),
                plainUser.getRoles().stream()
                        .map(Role::getName)
                        .collect(java.util.stream.Collectors.toSet()),
                "Global role của user không được thay đổi");
    }

    @Test
    void createDepartmentCouncil_rejectsDuplicateChairInRequest() {
        Department d1 = dept("d1");
        when(departmentRepository.findById("d1")).thenReturn(Optional.of(d1));
        when(innovationRoundRepository.findById("round-1")).thenReturn(Optional.of(openRound()));
        when(userRepository.findById("u1"))
                .thenReturn(Optional.of(councilUser("u1", d1, PredefinedRole.TV_HOI_DONG)));
        when(userRepository.findById("u2"))
                .thenReturn(Optional.of(councilUser("u2", d1, PredefinedRole.TV_HOI_DONG)));

        CouncilCreateRequest request =
                new CouncilCreateRequest(
                        null,
                        "HĐ mới",
                        null,
                        ReviewCouncilLevelEnum.KHOA,
                        "d1",
                        "round-1",
                        List.of(
                                new CouncilMemberCreateRequest("u1", CouncilRole.CHU_TICH),
                                new CouncilMemberCreateRequest("u2", CouncilRole.CHU_TICH),
                                new CouncilMemberCreateRequest("u3", CouncilRole.THU_KY),
                                new CouncilMemberCreateRequest("u4", CouncilRole.UY_VIEN)));

        AppException ex =
                assertThrows(
                        AppException.class, () -> councilService.createDepartmentCouncil(request));

        assertEquals(ErrorCode.DUPLICATE_ROLE_IN_COUNCIL, ex.getErrorCode());
        verify(councilRepository, never()).saveAndFlush(any(Council.class));
    }

    @Test
    void createSchoolCouncil_acceptsMembersWithoutSchoolCouncilRole() {
        when(innovationRoundRepository.findById("round-1"))
                .thenReturn(Optional.of(schoolScoringRound()));
        when(userRepository.findById("u1"))
                .thenReturn(Optional.of(councilUser("u1", null, PredefinedRole.TV_HOI_DONG)));
        when(userRepository.findById("u2"))
                .thenReturn(Optional.of(councilUser("u2", null, PredefinedRole.GIANG_VIEN)));
        when(userRepository.findById("u3"))
                .thenReturn(Optional.of(councilUser("u3", null, PredefinedRole.GIANG_VIEN)));
        when(councilRepository.saveAndFlush(any(Council.class))).thenAnswer(i -> i.getArgument(0));

        CouncilCreateRequest request =
                new CouncilCreateRequest(
                        null,
                        "HĐ Trường",
                        null,
                        ReviewCouncilLevelEnum.TRUONG,
                        null,
                        "round-1",
                        List.of(
                                new CouncilMemberCreateRequest("u1", CouncilRole.CHU_TICH),
                                new CouncilMemberCreateRequest("u2", CouncilRole.THU_KY),
                                new CouncilMemberCreateRequest("u3", CouncilRole.UY_VIEN)));

        councilService.createSchoolCouncil(request);

        verify(councilRepository).saveAndFlush(argThat(c -> c.getCouncilMembers().size() == 3));
    }

    @Test
    void createDepartmentCouncil_succeedsWithEligibleMembers() {
        Department d1 = dept("d1");
        when(departmentRepository.findById("d1")).thenReturn(Optional.of(d1));
        when(innovationRoundRepository.findById("round-1")).thenReturn(Optional.of(openRound()));
        when(userRepository.findById("u1"))
                .thenReturn(Optional.of(councilUser("u1", d1, PredefinedRole.TV_HOI_DONG)));
        when(userRepository.findById("u2"))
                .thenReturn(Optional.of(councilUser("u2", d1, "THU_KY")));
        when(userRepository.findById("u3"))
                .thenReturn(Optional.of(councilUser("u3", d1, PredefinedRole.TV_HOI_DONG)));
        when(councilRepository.saveAndFlush(any(Council.class))).thenAnswer(i -> i.getArgument(0));

        CouncilCreateRequest request =
                new CouncilCreateRequest(
                        null,
                        "HĐ hợp lệ",
                        null,
                        ReviewCouncilLevelEnum.KHOA,
                        "d1",
                        "round-1",
                        List.of(
                                new CouncilMemberCreateRequest("u1", CouncilRole.CHU_TICH),
                                new CouncilMemberCreateRequest("u2", CouncilRole.THU_KY),
                                new CouncilMemberCreateRequest("u3", CouncilRole.UY_VIEN)));

        councilService.createDepartmentCouncil(request);

        ArgumentCaptor<Council> captor = ArgumentCaptor.forClass(Council.class);
        verify(councilRepository).saveAndFlush(captor.capture());
        Council saved = captor.getValue();
        assertEquals(CouncilStatus.NEW, saved.getStatus());
        assertEquals(3, saved.getCouncilMembers().size());
        assertTrue(
                saved.getCouncilMembers().stream()
                        .anyMatch(m -> m.getRole() == CouncilRole.CHU_TICH));
        assertTrue(
                saved.getCouncilMembers().stream()
                        .anyMatch(m -> m.getRole() == CouncilRole.THU_KY));
        assertTrue(
                saved.getCouncilMembers().stream()
                        .anyMatch(m -> m.getRole() == CouncilRole.UY_VIEN));
    }

    @Test
    void assign_rejectsInnovationAlreadyAssignedToThisCouncil() {
        Council council = council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(innovationRepository.findAllById(List.of("i1")))
                .thenReturn(List.of(Innovation.builder().isScore(true).id("i1").build()));
        when(councilInnovationRepository.existsByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(true);

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.assignInnovationsToCouncil(
                                        "c1", new CouncilAssignInnovationRequest(List.of("i1"))));

        assertEquals(ErrorCode.COUNCIL_INNOVATION_ALREADY_ASSIGNED, ex.getErrorCode());
    }

    @Test
    void assign_rejectsUnknownInnovationId() {
        Council council = council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(innovationRepository.findAllById(List.of("i-unknown"))).thenReturn(List.of());

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.assignInnovationsToCouncil(
                                        "c1",
                                        new CouncilAssignInnovationRequest(List.of("i-unknown"))));

        assertEquals(ErrorCode.INNOVATION_NOT_EXISTED, ex.getErrorCode());
    }

    @Test
    void assign_rejectsInnovationFromDifferentRound() {
        Council council = council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        council.setInnovationRound(InnovationRound.builder().id("r1").build());
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));

        Innovation innovation =
                Innovation.builder()
                        .isScore(true)
                        .id("i1")
                        .status(InnovationStatus.SUBMITTED)
                        .innovationRound(InnovationRound.builder().id("r2").build())
                        .build();
        when(innovationRepository.findAllById(List.of("i1"))).thenReturn(List.of(innovation));
        when(councilInnovationRepository.existsByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(false);
        when(councilInnovationRepository.existsElsewhere(eq("i1"), any(), eq("r1"), eq("c1")))
                .thenReturn(false);

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.assignInnovationsToCouncil(
                                        "c1", new CouncilAssignInnovationRequest(List.of("i1"))));

        assertEquals(ErrorCode.INVALID_INNOVATION_ROUND, ex.getErrorCode());
    }

    @Test
    void assign_rejectsInnovationWithWrongStatus() {
        Council council = council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        council.setInnovationRound(openRound());
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));

        Innovation innovation =
                Innovation.builder()
                        .isScore(true)
                        .id("i1")
                        .status(InnovationStatus.KHOA_APPROVED)
                        .innovationRound(council.getInnovationRound())
                        .build();
        when(innovationRepository.findAllById(List.of("i1"))).thenReturn(List.of(innovation));
        when(councilInnovationRepository.existsByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(false);
        when(councilInnovationRepository.existsElsewhere(eq("i1"), any(), eq("round-1"), eq("c1")))
                .thenReturn(false);

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.assignInnovationsToCouncil(
                                        "c1", new CouncilAssignInnovationRequest(List.of("i1"))));

        assertEquals(ErrorCode.INVALID_INNOVATION_STATUS, ex.getErrorCode());
    }

    @Test
    void assign_rejectsInnovationFromOtherDepartment() {
        Council council = council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        council.setInnovationRound(openRound());
        council.setDepartment(dept("d1"));
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));

        User author = User.builder().id("au1").personalId("gv9").department(dept("d2")).build();
        Innovation innovation =
                Innovation.builder()
                        .isScore(true)
                        .id("i1")
                        .status(InnovationStatus.SUBMITTED)
                        .user(author)
                        .innovationRound(council.getInnovationRound())
                        .build();
        when(innovationRepository.findAllById(List.of("i1"))).thenReturn(List.of(innovation));
        when(councilInnovationRepository.existsByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(false);
        when(councilInnovationRepository.existsElsewhere(eq("i1"), any(), eq("round-1"), eq("c1")))
                .thenReturn(false);

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.assignInnovationsToCouncil(
                                        "c1", new CouncilAssignInnovationRequest(List.of("i1"))));

        assertEquals(ErrorCode.INVALID_INNOVATION_DEPARTMENT, ex.getErrorCode());
    }

    @Test
    void scoreInnovation_rejectsDuplicateScore() {
        when(councilRepository.findById("c1"))
                .thenReturn(
                        Optional.of(
                                council(
                                        "c1",
                                        CouncilStatus.IN_PROGRESS,
                                        ReviewCouncilLevelEnum.KHOA)));
        when(innovationRepository.findById("i1"))
                .thenReturn(Optional.of(Innovation.builder().isScore(true).id("i1").build()));
        when(councilInnovationRepository.existsByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(true);
        when(councilMemberRepository.findByCouncil_IdAndUser_Id("c1", "u-admin"))
                .thenReturn(Optional.of(CouncilMember.builder().id("cm-admin").build()));
        when(reviewScoreRepository.existsByCouncilMember_IdAndInnovation_Id("cm-admin", "i1"))
                .thenReturn(true);

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.scoreInnovation(
                                        "c1", "i1", new CouncilScoreRequest(80, null, null)));

        assertEquals(ErrorCode.INNOVATION_ALREADY_SCORING, ex.getErrorCode());
    }

    @Test
    void updateScore_throwsWhenScoreNotFound() {
        when(councilRepository.findById("c1"))
                .thenReturn(
                        Optional.of(
                                council(
                                        "c1",
                                        CouncilStatus.IN_PROGRESS,
                                        ReviewCouncilLevelEnum.KHOA)));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(Optional.of(CouncilInnovation.builder().build()));
        when(reviewScoreRepository.findById("s-missing")).thenReturn(Optional.empty());

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.updateScore(
                                        "c1",
                                        "i1",
                                        "s-missing",
                                        new CouncilScoreRequest(90, null, null)));

        assertEquals(ErrorCode.SCORE_NOT_EXISTED, ex.getErrorCode());
    }

    @Test
    void addMember_rejectsDuplicateMember() {
        when(councilRepository.findDetailById("c1"))
                .thenReturn(
                        Optional.of(
                                council(
                                        "c1",
                                        CouncilStatus.IN_PROGRESS,
                                        ReviewCouncilLevelEnum.KHOA)));
        when(userRepository.findById("u2"))
                .thenReturn(
                        Optional.of(
                                User.builder()
                                        .id("u2")
                                        .personalId("gv2")
                                        .fullName("GV 2")
                                        .build()));
        when(councilMemberRepository.existsByCouncil_IdAndUser_Id("c1", "u2")).thenReturn(true);

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.addMember(
                                        "c1",
                                        new CouncilMemberCreateRequest("u2", CouncilRole.UY_VIEN)));

        assertEquals(ErrorCode.DUPLICATE_COUNCIL_MEMBER, ex.getErrorCode());
    }

    // ── Lịch làm việc hội đồng ⊆ giai đoạn chấm của đợt ─────────────────────

    private CouncilCreateRequest scheduledRequest(Date start, Date end) {
        return new CouncilCreateRequest(
                null,
                "HĐ có lịch",
                null,
                ReviewCouncilLevelEnum.KHOA,
                "d1",
                "round-1",
                List.of(
                        new CouncilMemberCreateRequest("u1", CouncilRole.CHU_TICH),
                        new CouncilMemberCreateRequest("u2", CouncilRole.THU_KY),
                        new CouncilMemberCreateRequest("u3", CouncilRole.UY_VIEN)),
                start,
                end);
    }

    private void stubEligibleCreate() {
        Department d1 = dept("d1");
        when(departmentRepository.findById("d1")).thenReturn(Optional.of(d1));
        when(innovationRoundRepository.findById("round-1")).thenReturn(Optional.of(openRound()));
        for (String id : List.of("u1", "u2", "u3")) {
            lenient()
                    .when(userRepository.findById(id))
                    .thenReturn(Optional.of(councilUser(id, d1, PredefinedRole.GIANG_VIEN)));
        }
        lenient()
                .when(councilRepository.saveAndFlush(any(Council.class)))
                .thenAnswer(i -> i.getArgument(0));
    }

    private Date inDays(int days) {
        return new Date(System.currentTimeMillis() + days * DAY);
    }

    @Test
    void creationDistributesWaitingIdeasEvenlyAcrossActiveCouncils() {
        stubEligibleCreate();
        councilService.createDepartmentCouncil(scheduledRequest(null, null));
        verify(innovationRoundRepository).findForCouncilCreation("round-1");
        // chia đều (CouncilPlanner) các sáng kiến đang chờ vào mọi hội đồng Khoa đang hoạt động
        // của khoa, kể cả bài chưa ai chấm ở hội đồng cũ (rebalance) để hội đồng mới không trống
        verify(distribution)
                .distribute(
                        eq("round-1"), eq(ReviewCouncilLevelEnum.KHOA), eq("d1"), eq(true), any());
    }

    @Test
    void aDepartmentMayHaveSeveralCouncilsInOneRound() {
        stubEligibleCreate();
        // khoa đã có hội đồng trong đợt: vẫn lập thêm được
        // (không còn chặn "1 hội đồng / khoa / đợt")
        lenient()
                .when(
                        councilRepository
                                .existsByInnovationRound_IdAndDepartment_IdAndReviewCouncilLevelEnum(
                                        "round-1", "d1", ReviewCouncilLevelEnum.KHOA))
                .thenReturn(true);
        councilService.createDepartmentCouncil(scheduledRequest(null, null));
        verify(councilRepository).saveAndFlush(any());
    }

    @Test
    void creationBeforeScoringDoesNotAssignOrCreateCouncil() {
        stubEligibleCreate();
        when(innovationRoundRepository.findById("round-1"))
                .thenReturn(Optional.of(InnovationRoundTestFixtures.accepting()));
        assertEquals(
                ErrorCode.SCORING_WINDOW_CLOSED,
                assertThrows(
                                AppException.class,
                                () ->
                                        councilService.createDepartmentCouncil(
                                                scheduledRequest(null, null)))
                        .getErrorCode());
        verify(councilRepository, never()).saveAndFlush(any());
        verifyNoInteractions(innovationRepository);
    }

    @Test
    void createCouncil_persistsScheduleInsideScoringPhase() {
        stubEligibleCreate();

        councilService.createDepartmentCouncil(scheduledRequest(inDays(-2), inDays(5)));

        ArgumentCaptor<Council> captor = ArgumentCaptor.forClass(Council.class);
        verify(councilRepository).saveAndFlush(captor.capture());
        Council saved = captor.getValue();
        assertNotNull(saved.getStartDate());
        assertNotNull(saved.getEndDate());
        assertFalse(saved.getStartDate().after(saved.getEndDate()));
        assertTrue(
                saved.getFinishAt().after(saved.getEndDate()),
                "finishAt đồng bộ = cuối ngày endDate");
    }

    @Test
    void createCouncil_defaultsScheduleToScoringPhaseWhenOmitted() {
        stubEligibleCreate();

        councilService.createDepartmentCouncil(scheduledRequest(null, null));

        ArgumentCaptor<Council> captor = ArgumentCaptor.forClass(Council.class);
        verify(councilRepository).saveAndFlush(captor.capture());
        assertNotNull(captor.getValue().getStartDate());
        assertNotNull(captor.getValue().getEndDate());
    }

    @Test
    void createCouncil_rejectsStartAfterEnd() {
        stubEligibleCreate();

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.createDepartmentCouncil(
                                        scheduledRequest(inDays(5), inDays(2))));

        assertEquals(ErrorCode.COUNCIL_SCHEDULE_INVALID, ex.getErrorCode());
        verify(councilRepository, never()).saveAndFlush(any(Council.class));
    }

    @Test
    void createCouncil_rejectsEndAfterScoringPhase() {
        stubEligibleCreate();

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.createDepartmentCouncil(
                                        scheduledRequest(inDays(1), inDays(11))));

        assertEquals(ErrorCode.COUNCIL_SCHEDULE_OUT_OF_PHASE, ex.getErrorCode());
        verify(councilRepository, never()).saveAndFlush(any(Council.class));
    }

    @Test
    void createCouncil_rejectsStartBeforeScoringPhase() {
        stubEligibleCreate();

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.createDepartmentCouncil(
                                        scheduledRequest(inDays(-11), inDays(3))));

        assertEquals(ErrorCode.COUNCIL_SCHEDULE_OUT_OF_PHASE, ex.getErrorCode());
    }

    @Test
    void createCouncil_rejectsRoundWithoutScoringPhaseForLevel() {
        stubEligibleCreate();
        InnovationRound onlyTruong = openRound();
        onlyTruong
                .getInnovationPhases()
                .removeIf(ph -> ph.getReviewCouncilLevel() == ReviewCouncilLevelEnum.KHOA);
        when(innovationRoundRepository.findById("round-1")).thenReturn(Optional.of(onlyTruong));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.createDepartmentCouncil(
                                        scheduledRequest(inDays(1), inDays(3))));

        assertEquals(ErrorCode.COUNCIL_SCORING_PHASE_NOT_FOUND, ex.getErrorCode());
    }

    @Test
    void createCouncil_rejectsDisabledUser() {
        stubEligibleCreate();
        User locked = councilUser("u2", dept("d1"), PredefinedRole.GIANG_VIEN);
        locked.setDisabled(true);
        when(userRepository.findById("u2")).thenReturn(Optional.of(locked));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () -> councilService.createDepartmentCouncil(scheduledRequest(null, null)));

        assertEquals(ErrorCode.COUNCIL_MEMBER_USER_DISABLED, ex.getErrorCode());
        verify(councilRepository, never()).saveAndFlush(any(Council.class));
    }

    @Test
    void updateCouncil_rejectsScheduleOutsideCurrentScoringPhase() {
        Council council = council("c1", CouncilStatus.NEW, ReviewCouncilLevelEnum.KHOA);
        council.setInnovationRound(openRound());
        council.setStartDate(inDays(-1));
        council.setEndDate(inDays(3));
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.updateCouncil(
                                        "c1",
                                        new fit.iuh.innovation.dto.request.council
                                                .CouncilUpdateRequest(
                                                "HĐ", null, null, null, inDays(20))));

        assertEquals(ErrorCode.COUNCIL_SCHEDULE_OUT_OF_PHASE, ex.getErrorCode());
        assertEquals(
                inDays(3).getTime() / DAY,
                council.getEndDate().getTime() / DAY,
                "lịch cũ giữ nguyên khi bị từ chối");
    }

    @Test
    void updateCouncil_movesEndDateKeepingStart() {
        Council council = council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        council.setInnovationRound(openRound());
        council.setStartDate(inDays(-1));
        council.setEndDate(inDays(3));
        Date originalStart = council.getStartDate();
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(councilRepository.save(any(Council.class))).thenAnswer(i -> i.getArgument(0));

        councilService.updateCouncil(
                "c1",
                new fit.iuh.innovation.dto.request.council.CouncilUpdateRequest(
                        "HĐ", null, null, null, inDays(8)));

        assertEquals(originalStart.getTime() / DAY, council.getStartDate().getTime() / DAY);
        assertEquals(inDays(8).getTime() / DAY, council.getEndDate().getTime() / DAY);
    }

    @Test
    void scoreInnovation_rejectsOutsideCouncilWorkingDays() {
        // Đợt có lịch đầy đủ hợp lệ: nộp [-20,-11], chấm Khoa [-10,10],
        // công bố [15,20] → hôm nay được chấm ở cấp đợt
        InnovationRound round = openRound();
        round.setInnovationPhases(
                new HashSet<>(
                        List.of(
                                InnovationPhase.builder()
                                        .name("Nộp")
                                        .phaseType(PhaseTypeEnum.SUBMISSION)
                                        .phaseOrder(1)
                                        .startDate(inDays(-20))
                                        .endDate(inDays(-11))
                                        .build(),
                                InnovationPhase.builder()
                                        .name("Chấm")
                                        .phaseType(PhaseTypeEnum.SCORING)
                                        .phaseOrder(2)
                                        .reviewCouncilLevel(ReviewCouncilLevelEnum.KHOA)
                                        .startDate(inDays(-10))
                                        .endDate(inDays(10))
                                        .build(),
                                InnovationPhase.builder()
                                        .name("Công bố")
                                        .phaseType(PhaseTypeEnum.ANNOUNCEMENT)
                                        .phaseOrder(3)
                                        .startDate(inDays(15))
                                        .endDate(inDays(20))
                                        .build())));
        Council council = council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        council.setInnovationRound(round);
        council.setStartDate(inDays(3)); // hội đồng chưa bắt đầu dù giai đoạn chấm đã mở
        council.setEndDate(inDays(8));
        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(innovationRepository.findById("i1"))
                .thenReturn(Optional.of(Innovation.builder().isScore(true).id("i1").build()));
        when(councilInnovationRepository.existsByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(true);
        when(councilMemberRepository.findByCouncil_IdAndUser_Id("c1", "u-admin"))
                .thenReturn(
                        Optional.of(
                                CouncilMember.builder()
                                        .id("cm1")
                                        .council(council)
                                        .user(currentUser)
                                        .build()));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.scoreInnovation(
                                        "c1",
                                        "i1",
                                        new fit.iuh.innovation.dto.request.council
                                                .CouncilScoreRequest(80, null, null)));

        assertEquals(ErrorCode.COUNCIL_OUTSIDE_WORKING_SCHEDULE, ex.getErrorCode());
        verify(reviewScoreRepository, never()).save(any());
    }
}
