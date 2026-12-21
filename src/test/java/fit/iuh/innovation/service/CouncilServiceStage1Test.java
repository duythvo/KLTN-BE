package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.dto.request.council.CouncilAssignInnovationRequest;
import fit.iuh.innovation.dto.request.council.CouncilCreateRequest;
import fit.iuh.innovation.dto.request.council.CouncilMemberCreateRequest;
import fit.iuh.innovation.dto.request.council.CouncilScoreRequest;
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
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.context.SecurityContextHolder;

/** Unit test cho các fix Giai đoạn 1 của module Hội đồng. */
@ExtendWith(MockitoExtension.class)
class CouncilServiceStage1Test {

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

    private User member(String id, String personalId, Department department) {
        return User.builder()
                .id(id)
                .personalId(personalId)
                .fullName("User " + id)
                .department(department)
                .roles(Set.of(roleNamed(PredefinedRole.GIANG_VIEN)))
                .build();
    }

    private Council council(String id, CouncilStatus status, ReviewCouncilLevelEnum level) {
        return Council.builder()
                .id(id)
                .code("HD-TEST-01")
                .name("Hội đồng test")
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

    private void loginAs(String personalId) {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new fit.iuh.innovation.support.UserRolesAuthentication(
                                personalId,
                                () -> userRepository.findByPersonalId(personalId).orElse(null)));
    }

    // ── T1.3: scoreInnovation guards ───────────────────────────────────────────

    @Test
    void scoreInnovation_rejectsWhenInnovationNotAssignedToCouncil() {
        Council council = council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(innovationRepository.findById("i1"))
                .thenReturn(Optional.of(Innovation.builder().isScore(true).id("i1").build()));
        when(councilInnovationRepository.existsByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(false);

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.scoreInnovation(
                                        "c1", "i1", new CouncilScoreRequest(80, null, null)));
        assertEquals(ErrorCode.INNOVATION_NOT_ASSIGNED_TO_COUNCIL, ex.getErrorCode());
    }

    @Test
    void scoreInnovation_rejectsWhenCouncilCompleted() {
        Council council = council("c1", CouncilStatus.COMPLETED, ReviewCouncilLevelEnum.KHOA);
        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.scoreInnovation(
                                        "c1", "i1", new CouncilScoreRequest(80, null, null)));
        assertEquals(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY, ex.getErrorCode());
        verifyNoInteractions(innovationRepository);
    }

    @Test
    void scoreInnovation_rejectsMissingDetailedScores() {
        Council council = council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        council.setInnovationRound(
                InnovationRoundTestFixtures.scoring(ReviewCouncilLevelEnum.KHOA));
        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(innovationRepository.findById("i1"))
                .thenReturn(Optional.of(Innovation.builder().isScore(true).id("i1").build()));
        when(councilInnovationRepository.existsByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(true);
        when(councilMemberRepository.findByCouncil_IdAndUser_Id("c1", "u-admin"))
                .thenReturn(Optional.of(CouncilMember.builder().id("cm-admin").build()));
        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.scoreInnovation(
                                        "c1", "i1", new CouncilScoreRequest(80, null, null)));
        assertEquals(ErrorCode.SCORE_OUT_OF_RANGE, ex.getErrorCode());
        verify(reviewScoreRepository, never()).save(any());
    }

    @Test
    void scoreInnovation_rejectsWhenCurrentUserNotMember() {
        Council council = council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(innovationRepository.findById("i1"))
                .thenReturn(Optional.of(Innovation.builder().isScore(true).id("i1").build()));
        when(councilInnovationRepository.existsByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(true);
        when(userRepository.findByPersonalId("admin")).thenReturn(Optional.of(currentUser));
        when(councilMemberRepository.findByCouncil_IdAndUser_Id("c1", "u-admin"))
                .thenReturn(Optional.empty());

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.scoreInnovation(
                                        "c1", "i1", new CouncilScoreRequest(80, null, null)));
        assertEquals(ErrorCode.COUNCIL_MEMBER_NOT_EXISTED, ex.getErrorCode());
    }

    // ── T1.4: removeInnovationFromCouncil ──────────────────────────────────────

    @Test
    void removeInnovation_rejectsWhenCouncilCompleted() {
        when(councilRepository.findById("c1"))
                .thenReturn(
                        Optional.of(
                                council(
                                        "c1",
                                        CouncilStatus.COMPLETED,
                                        ReviewCouncilLevelEnum.KHOA)));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () -> councilService.removeInnovationFromCouncil("c1", "i1"));
        assertEquals(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY, ex.getErrorCode());
        verifyNoInteractions(councilInnovationRepository);
    }

    @Test
    void removeInnovation_usesCorrectErrorWhenNotAssigned() {
        when(councilRepository.findById("c1"))
                .thenReturn(
                        Optional.of(
                                council(
                                        "c1",
                                        CouncilStatus.IN_PROGRESS,
                                        ReviewCouncilLevelEnum.KHOA)));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(Optional.empty());

        AppException ex =
                assertThrows(
                        AppException.class,
                        () -> councilService.removeInnovationFromCouncil("c1", "i1"));
        assertEquals(ErrorCode.INNOVATION_NOT_ASSIGNED_TO_COUNCIL, ex.getErrorCode());
    }

    @Test
    void removeInnovation_revertsStatusToSubmittedAndDeletesScores() {
        Council council = council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        Innovation innovation =
                Innovation.builder()
                        .isScore(true)
                        .id("i1")
                        .status(InnovationStatus.PENDING_KHOA_REVIEW)
                        .build();
        CouncilInnovation ci =
                CouncilInnovation.builder()
                        .id("ci1")
                        .council(council)
                        .innovation(innovation)
                        .build();

        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(Optional.of(ci));
        when(councilInnovationRepository.countByCouncil_Id("c1")).thenReturn(1L);

        councilService.removeInnovationFromCouncil("c1", "i1");

        assertEquals(
                InnovationStatus.SUBMITTED,
                innovation.getStatus(),
                "Sáng kiến phải quay về SUBMITTED sau khi gỡ phân công");
        verify(reviewScoreRepository).deleteByCouncilMember_Council_IdAndInnovation_Id("c1", "i1");
        verify(councilInnovationRepository).delete(ci);
        verify(innovationRepository).save(innovation);
    }

    @Test
    void removeInnovation_resetsCouncilToNewWhenLastInnovationRemoved() {
        Council council = council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        Innovation innovation =
                Innovation.builder()
                        .isScore(true)
                        .id("i1")
                        .status(InnovationStatus.PENDING_KHOA_REVIEW)
                        .build();
        CouncilInnovation ci =
                CouncilInnovation.builder()
                        .id("ci1")
                        .council(council)
                        .innovation(innovation)
                        .build();

        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(Optional.of(ci));
        when(councilInnovationRepository.countByCouncil_Id("c1")).thenReturn(0L);

        councilService.removeInnovationFromCouncil("c1", "i1");

        assertEquals(
                CouncilStatus.NEW, council.getStatus(), "HĐ không còn sáng kiến phải quay về NEW");
        verify(councilRepository).save(council);
    }

    // ── T1.7: assignInnovations validation ─────────────────────────────────────

    @Test
    void assign_rejectsDuplicateInnovationIds() {
        when(councilRepository.findDetailById("c1"))
                .thenReturn(
                        Optional.of(council("c1", CouncilStatus.NEW, ReviewCouncilLevelEnum.KHOA)));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.assignInnovationsToCouncil(
                                        "c1",
                                        new CouncilAssignInnovationRequest(List.of("i1", "i1"))));
        assertEquals(ErrorCode.DUPLICATE_INNOVATION_IN_REQUEST, ex.getErrorCode());
    }

    @Test
    void assign_rejectsWhenCouncilCompleted() {
        when(councilRepository.findDetailById("c1"))
                .thenReturn(
                        Optional.of(
                                council(
                                        "c1",
                                        CouncilStatus.COMPLETED,
                                        ReviewCouncilLevelEnum.KHOA)));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.assignInnovationsToCouncil(
                                        "c1", new CouncilAssignInnovationRequest(List.of("i1"))));
        assertEquals(ErrorCode.COUNCIL_STATUS_INVALID, ex.getErrorCode());
    }

    @Test
    void assign_rejectsInnovationAssignedToOtherCouncilSameLevelAndRound() {
        Council council = council("c1", CouncilStatus.NEW, ReviewCouncilLevelEnum.KHOA);
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(innovationRepository.findAllById(List.of("i1")))
                .thenReturn(
                        List.of(
                                Innovation.builder()
                                        .isScore(true)
                                        .id("i1")
                                        .status(InnovationStatus.SUBMITTED)
                                        .build()));
        when(councilInnovationRepository.existsByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(false);
        when(councilInnovationRepository.existsElsewhere(
                        eq("i1"), eq(ReviewCouncilLevelEnum.KHOA), isNull(), eq("c1")))
                .thenReturn(true);

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.assignInnovationsToCouncil(
                                        "c1", new CouncilAssignInnovationRequest(List.of("i1"))));
        assertEquals(ErrorCode.COUNCIL_INNOVATION_ASSIGNED_ELSEWHERE, ex.getErrorCode());
    }

    // ── T1.8: removeMember ─────────────────────────────────────────────────────

    @Test
    void removeMember_rejectsWhenMemberHasScores() {
        Council council = council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        CouncilMember member =
                CouncilMember.builder()
                        .id("cm1")
                        .council(council)
                        .role(CouncilRole.UY_VIEN)
                        .build();
        council.getCouncilMembers().add(member);

        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(councilMemberRepository.findByCouncil_IdAndUser_Id("c1", "u1"))
                .thenReturn(Optional.of(member));
        when(reviewScoreRepository.existsByCouncilMember_Id("cm1")).thenReturn(true);

        AppException ex =
                assertThrows(AppException.class, () -> councilService.removeMember("c1", "u1"));
        assertEquals(ErrorCode.COUNCIL_MEMBER_HAS_SCORES, ex.getErrorCode());
        verify(councilMemberRepository, never()).delete(any());
    }

    @Test
    void removeMember_rejectsWhenCouncilCompleted() {
        when(councilRepository.findDetailById("c1"))
                .thenReturn(
                        Optional.of(
                                council(
                                        "c1",
                                        CouncilStatus.COMPLETED,
                                        ReviewCouncilLevelEnum.KHOA)));

        AppException ex =
                assertThrows(AppException.class, () -> councilService.removeMember("c1", "u1"));
        assertEquals(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY, ex.getErrorCode());
    }

    // ── Chuyển sáng kiến giữa các hội đồng ───────────────────────────────────

    private Council sibling(String id, Department dept, InnovationRound round, String... userIds) {
        Council c = council(id, CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        c.setDepartment(dept);
        c.setInnovationRound(round);
        CouncilRole[] roles = {CouncilRole.CHU_TICH, CouncilRole.THU_KY};
        for (int n = 0; n < userIds.length; n++)
            c.getCouncilMembers()
                    .add(
                            CouncilMember.builder()
                                    .id(id + "-" + userIds[n])
                                    .council(c)
                                    .user(member(userIds[n], "p" + userIds[n], dept))
                                    .role(n < 2 ? roles[n] : CouncilRole.UY_VIEN)
                                    .build());
        return c;
    }

    @Test
    void moveInnovation_intoACouncilWhereTheAuthorSitsIsAllowed() {
        Department dept = Department.builder().id("d1").build();
        InnovationRound round = openRound();
        Council source = sibling("c1", dept, round, "a1", "a2", "a3");
        Council target = sibling("c2", dept, round, "b1", "b2", "b3");
        User author = target.getCouncilMembers().iterator().next().getUser();
        Innovation idea =
                Innovation.builder()
                        .id("i1")
                        .user(author)
                        .isScore(true)
                        .status(InnovationStatus.PENDING_KHOA_REVIEW)
                        .build();
        when(councilRepository.findById("c1")).thenReturn(Optional.of(source));
        when(councilRepository.findById("c2")).thenReturn(Optional.of(target));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(
                        Optional.of(
                                CouncilInnovation.builder()
                                        .council(source)
                                        .innovation(idea)
                                        .build()));
        when(distribution.move(
                        eq("round-1"),
                        eq(ReviewCouncilLevelEnum.KHOA),
                        eq("d1"),
                        anyMap(),
                        anyString()))
                .thenReturn(1);

        assertDoesNotThrow(() -> councilService.moveInnovation("c1", "i1", "c2"));
        verify(distribution)
                .move(
                        eq("round-1"),
                        eq(ReviewCouncilLevelEnum.KHOA),
                        eq("d1"),
                        argThat(m -> m.get("i1") == target),
                        anyString());
    }

    // ── T1.9: addMember eligibility ────────────────────────────────────────────

    private User khoaStaff() {
        return User.builder()
                .id("u1")
                .personalId("gv1")
                .fullName("Giảng viên 1")
                .roles(Set.of(roleNamed(PredefinedRole.GIANG_VIEN)))
                .build();
    }

    private Role roleNamed(String name) {
        Role role = new Role();
        role.setName(name);
        return role;
    }

    /**
     * Nới lỏng: user active không có role hội đồng vẫn được thêm; vai trò HĐ nằm ở
     * CouncilMember.role.
     */
    @Test
    void addMember_acceptsUserWithoutCouncilRole_andKeepsGlobalRoles() {
        Council council = council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        Role giangVien = roleNamed("GIANG_VIEN");
        User user =
                User.builder()
                        .id("u1")
                        .personalId("gv1")
                        .roles(new HashSet<>(Set.of(giangVien)))
                        .build();
        when(userRepository.findById("u1")).thenReturn(Optional.of(user));
        when(councilMemberRepository.existsByCouncil_IdAndUser_Id("c1", "u1")).thenReturn(false);
        when(councilRepository.save(any(Council.class))).thenAnswer(inv -> inv.getArgument(0));

        councilService.addMember("c1", new CouncilMemberCreateRequest("u1", CouncilRole.THU_KY));

        verify(councilMemberRepository)
                .saveAndFlush(
                        argThat(m -> m.getUser() == user && m.getRole() == CouncilRole.THU_KY));
        assertEquals(Set.of(giangVien), user.getRoles(), "Global role không được thay đổi");
    }

    @Test
    void addMember_rejectsDisabledUser() {
        Council council = council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        User locked = User.builder().id("u1").personalId("gv1").disabled(true).build();
        when(userRepository.findById("u1")).thenReturn(Optional.of(locked));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.addMember(
                                        "c1",
                                        new CouncilMemberCreateRequest("u1", CouncilRole.UY_VIEN)));
        assertEquals(ErrorCode.COUNCIL_MEMBER_USER_DISABLED, ex.getErrorCode());
        verify(councilMemberRepository, never()).saveAndFlush(any());
    }

    @Test
    void addMember_rejectsUnknownUser() {
        when(councilRepository.findDetailById("c1"))
                .thenReturn(
                        Optional.of(council("c1", CouncilStatus.NEW, ReviewCouncilLevelEnum.KHOA)));
        when(userRepository.findById("ghost")).thenReturn(Optional.empty());

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.addMember(
                                        "c1",
                                        new CouncilMemberCreateRequest(
                                                "ghost", CouncilRole.UY_VIEN)));
        assertEquals(ErrorCode.USER_NOT_EXISTED, ex.getErrorCode());
    }

    /** Race: 2 request cùng thêm 1 user vượt qua check exists → DB unique constraint chốt chặn. */
    @Test
    void addMember_mapsConcurrentUniqueViolationToDuplicateMember() {
        when(councilRepository.findDetailById("c1"))
                .thenReturn(
                        Optional.of(council("c1", CouncilStatus.NEW, ReviewCouncilLevelEnum.KHOA)));
        when(userRepository.findById("u1")).thenReturn(Optional.of(khoaStaff()));
        when(councilMemberRepository.existsByCouncil_IdAndUser_Id("c1", "u1")).thenReturn(false);
        when(councilMemberRepository.saveAndFlush(any(CouncilMember.class)))
                .thenThrow(
                        new org.springframework.dao.DataIntegrityViolationException(
                                "uk_council_member_user"));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.addMember(
                                        "c1",
                                        new CouncilMemberCreateRequest("u1", CouncilRole.UY_VIEN)));
        assertEquals(ErrorCode.DUPLICATE_COUNCIL_MEMBER, ex.getErrorCode());
    }

    @Test
    void addMember_mapsConcurrentLeaderViolationToDuplicateRole() {
        when(councilRepository.findDetailById("c1"))
                .thenReturn(
                        Optional.of(council("c1", CouncilStatus.NEW, ReviewCouncilLevelEnum.KHOA)));
        when(userRepository.findById("u1")).thenReturn(Optional.of(khoaStaff()));
        when(councilMemberRepository.existsByCouncil_IdAndUser_Id("c1", "u1")).thenReturn(false);
        when(councilMemberRepository.saveAndFlush(any(CouncilMember.class)))
                .thenThrow(
                        new org.springframework.dao.DataIntegrityViolationException(
                                "uk_council_member_single_leader"));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.addMember(
                                        "c1",
                                        new CouncilMemberCreateRequest(
                                                "u1", CouncilRole.CHU_TICH)));
        assertEquals(ErrorCode.DUPLICATE_ROLE_IN_COUNCIL, ex.getErrorCode());
    }

    @Test
    void addMember_rejectsDuplicateChairpersonRole() {
        Council council = council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        council.getCouncilMembers()
                .add(CouncilMember.builder().id("cm0").role(CouncilRole.CHU_TICH).build());

        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(userRepository.findById("u1")).thenReturn(Optional.of(khoaStaff()));
        when(councilMemberRepository.existsByCouncil_IdAndUser_Id("c1", "u1")).thenReturn(false);

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.addMember(
                                        "c1",
                                        new CouncilMemberCreateRequest(
                                                "u1", CouncilRole.CHU_TICH)));
        assertEquals(ErrorCode.DUPLICATE_ROLE_IN_COUNCIL, ex.getErrorCode());
    }

    @Test
    void addMember_rejectsCouncilCompleted() {
        when(councilRepository.findDetailById("c1"))
                .thenReturn(
                        Optional.of(
                                council(
                                        "c1",
                                        CouncilStatus.COMPLETED,
                                        ReviewCouncilLevelEnum.KHOA)));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.addMember(
                                        "c1",
                                        new CouncilMemberCreateRequest("u1", CouncilRole.UY_VIEN)));
        assertEquals(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY, ex.getErrorCode());
    }

    @Test
    void addMember_rejectsDepartmentMismatchForKhoaCouncil() {
        Department khoaA = Department.builder().id("d1").departmentName("Khoa A").build();
        Department khoaB = Department.builder().id("d2").departmentName("Khoa B").build();

        Council council = council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        council.setDepartment(khoaA);

        User user =
                User.builder()
                        .id("u1")
                        .personalId("gv1")
                        .department(khoaB)
                        .roles(Set.of(roleNamed(PredefinedRole.GIANG_VIEN)))
                        .build();

        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(userRepository.findById("u1")).thenReturn(Optional.of(user));
        when(councilMemberRepository.existsByCouncil_IdAndUser_Id("c1", "u1")).thenReturn(false);

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.addMember(
                                        "c1",
                                        new CouncilMemberCreateRequest("u1", CouncilRole.UY_VIEN)));
        assertEquals(ErrorCode.COUNCIL_MEMBER_DEPARTMENT_MISMATCH, ex.getErrorCode());
    }

    @Test
    void addMember_allowsAuthorOfAssignedInnovation() {
        Department khoaA = Department.builder().id("d1").departmentName("Khoa A").build();
        Council council = council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        council.setDepartment(khoaA);

        User author =
                User.builder()
                        .id("u1")
                        .personalId("gv1")
                        .department(khoaA)
                        .roles(Set.of(roleNamed(PredefinedRole.GIANG_VIEN)))
                        .build();
        Innovation innovation = Innovation.builder().isScore(true).id("i1").user(author).build();
        council.getCouncilInnovations()
                .add(
                        CouncilInnovation.builder()
                                .id("ci1")
                                .council(council)
                                .innovation(innovation)
                                .build());

        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(userRepository.findById("u1")).thenReturn(Optional.of(author));
        when(councilMemberRepository.existsByCouncil_IdAndUser_Id("c1", "u1")).thenReturn(false);

        assertDoesNotThrow(
                () ->
                        councilService.addMember(
                                "c1", new CouncilMemberCreateRequest("u1", CouncilRole.UY_VIEN)));
        verify(councilMemberRepository).saveAndFlush(any(CouncilMember.class));
    }

    @Test
    void addMember_successWhenEligible() {
        Department khoaA = Department.builder().id("d1").departmentName("Khoa A").build();
        Council council = council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        council.setDepartment(khoaA);

        User user =
                User.builder()
                        .id("u1")
                        .personalId("gv1")
                        .department(khoaA)
                        .roles(Set.of(roleNamed(PredefinedRole.GIANG_VIEN)))
                        .build();

        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(userRepository.findById("u1")).thenReturn(Optional.of(user));
        when(councilMemberRepository.existsByCouncil_IdAndUser_Id("c1", "u1")).thenReturn(false);
        when(councilMemberRepository.saveAndFlush(any(CouncilMember.class)))
                .thenAnswer(inv -> inv.getArgument(0));
        when(councilRepository.save(any(Council.class))).thenAnswer(inv -> inv.getArgument(0));
        when(councilMapper.toCouncilResponse(any(Council.class)))
                .thenReturn(
                        new fit.iuh.innovation.dto.response.council.CouncilResponse(
                                "c1",
                                "HD-TEST-01",
                                "Hội đồng mới",
                                null,
                                ReviewCouncilLevelEnum.KHOA,
                                CouncilStatus.IN_PROGRESS,
                                "d1",
                                "Khoa A",
                                null,
                                null,
                                null,
                                null,
                                List.of(),
                                0,
                                null));

        assertNotNull(
                councilService.addMember(
                        "c1", new CouncilMemberCreateRequest("u1", CouncilRole.UY_VIEN)));
        assertEquals(1, council.getCouncilMembers().size());
    }

    // ── T1.10: create council validation ───────────────────────────────────────

    private CouncilCreateRequest createRequest(Date finishAt) {
        return new CouncilCreateRequest(
                null,
                "Hội đồng mới",
                finishAt,
                ReviewCouncilLevelEnum.KHOA,
                "d1",
                "round-1",
                validMembers());
    }

    @Test
    void createDepartmentCouncil_rejectsClosedRound() {
        InnovationRound closed = openRound();
        closed.setEndDate(new Date(System.currentTimeMillis() - 1000L));

        when(departmentRepository.findById("d1"))
                .thenReturn(Optional.of(Department.builder().id("d1").build()));
        when(innovationRoundRepository.findById("round-1")).thenReturn(Optional.of(closed));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () -> councilService.createDepartmentCouncil(createRequest(null)));
        assertEquals(ErrorCode.INNOVATION_ROUND_NOT_ACTIVE, ex.getErrorCode());
    }

    @Test
    void createDepartmentCouncil_rejectsCancelledRound() {
        InnovationRound cancelled = openRound();
        cancelled.setInnovationRoundStatus(InnovationRoundStatus.DISABLED);

        when(departmentRepository.findById("d1"))
                .thenReturn(Optional.of(Department.builder().id("d1").build()));
        when(innovationRoundRepository.findById("round-1")).thenReturn(Optional.of(cancelled));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () -> councilService.createDepartmentCouncil(createRequest(null)));
        assertEquals(ErrorCode.INNOVATION_ROUND_NOT_ACTIVE, ex.getErrorCode());
    }

    @Test
    void createDepartmentCouncil_rejectsFinishAtInPast() {
        when(departmentRepository.findById("d1"))
                .thenReturn(Optional.of(Department.builder().id("d1").build()));
        when(innovationRoundRepository.findById("round-1")).thenReturn(Optional.of(openRound()));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.createDepartmentCouncil(
                                        createRequest(
                                                new Date(System.currentTimeMillis() - 60_000L))));
        assertEquals(ErrorCode.COUNCIL_FINISH_AT_INVALID, ex.getErrorCode());
    }

    @Test
    void createDepartmentCouncil_rejectsWrongLevel() {
        CouncilCreateRequest request =
                new CouncilCreateRequest(
                        null,
                        "Hội đồng",
                        null,
                        ReviewCouncilLevelEnum.TRUONG,
                        "d1",
                        "round-1",
                        validMembers());

        AppException ex =
                assertThrows(
                        AppException.class, () -> councilService.createDepartmentCouncil(request));
        assertEquals(ErrorCode.ROLE_NOT_ALLOWED, ex.getErrorCode());
    }

    // ── T1.1: error codes được khai báo đúng ──────────────────────────────────

    @Test
    void newErrorCodesAreUniqueAndDefined() {
        List<ErrorCode> codes =
                List.of(
                        ErrorCode.COUNCIL_STATUS_INVALID,
                        ErrorCode.INNOVATION_NOT_ASSIGNED_TO_COUNCIL,
                        ErrorCode.SCORE_OUT_OF_RANGE,
                        ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY,
                        ErrorCode.DUPLICATE_ROLE_IN_COUNCIL,
                        ErrorCode.COUNCIL_MEMBER_HAS_SCORES,
                        ErrorCode.COUNCIL_INNOVATION_ASSIGNED_ELSEWHERE,
                        ErrorCode.DUPLICATE_INNOVATION_IN_REQUEST,
                        ErrorCode.COUNCIL_MEMBER_ROLE_NOT_ALLOWED,
                        ErrorCode.COUNCIL_MEMBER_DEPARTMENT_MISMATCH,
                        ErrorCode.COUNCIL_FINISH_AT_INVALID);
        Set<Integer> distinctCodes = new HashSet<>();
        for (ErrorCode code : codes) {
            assertNotNull(code.getMessage());
            assertTrue(distinctCodes.add(code.getCode()), "Mã lỗi trùng: " + code.getCode());
        }
        Set<Integer> allCodes =
                EnumSet.allOf(ErrorCode.class).stream()
                        .map(ErrorCode::getCode)
                        .collect(java.util.stream.Collectors.toSet());
        assertEquals(
                allCodes.size(),
                EnumSet.allOf(ErrorCode.class).size(),
                "Mã lỗi bị trùng trong enum");
    }
}
