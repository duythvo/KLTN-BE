package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import fit.iuh.innovation.dto.request.council.CouncilCreateRequest;
import fit.iuh.innovation.dto.request.council.CouncilMemberCreateRequest;
import fit.iuh.innovation.dto.request.council.CouncilUpdateRequest;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.entity.enums.CouncilRole;
import fit.iuh.innovation.entity.enums.CouncilStatus;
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
import java.lang.reflect.Method;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Unit test cho Giai đoạn 3: chống IDOR (scope xem/quản lý hội đồng), scope danh sách + cache key,
 * kiểm tra optimistic lock mapping.
 */
@ExtendWith(MockitoExtension.class)
class CouncilServiceStage3Test {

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

    @BeforeEach
    void setUp() {
        lenient()
                .when(councilMapper.toCouncilResponse(any()))
                .thenAnswer(
                        inv ->
                                new fit.iuh.innovation.mapper.CouncilMapperImpl()
                                        .toCouncilResponse(inv.getArgument(0)));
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
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new fit.iuh.innovation.support.UserRolesAuthentication(
                                "admin",
                                () -> userRepository.findByPersonalId("admin").orElse(null)));
    }

    // ── Helpers ────────────────────────────────────────────────────────────────

    private Department dept(String id) {
        return Department.builder().id(id).departmentName("Khoa " + id).build();
    }

    private User user(String id, String personalId, Department department, String roleName) {
        return User.builder()
                .id(id)
                .personalId(personalId)
                .fullName("User " + id)
                .department(department)
                .roles(Set.of(Role.builder().name(roleName).build()))
                .build();
    }

    private Council council(
            String id, CouncilStatus status, ReviewCouncilLevelEnum level, Department department) {
        return Council.builder()
                .id(id)
                .code("HD-SCOPE-01")
                .name("Hội đồng scope")
                .status(status)
                .reviewCouncilLevelEnum(level)
                .department(department)
                .councilMembers(new HashSet<>())
                .councilInnovations(new HashSet<>())
                .build();
    }

    private User loginAsUser(User user) {
        SecurityContextHolder.getContext()
                .setAuthentication(
                        new fit.iuh.innovation.support.UserRolesAuthentication(
                                user.getPersonalId(),
                                () ->
                                        userRepository
                                                .findByPersonalId(user.getPersonalId())
                                                .orElse(null)));
        when(userRepository.findByPersonalId(user.getPersonalId())).thenReturn(Optional.of(user));
        return user;
    }

    // ── Scope XEM (T3.2) ───────────────────────────────────────────────────────

    @Test
    void getCouncil_deniesUserFromOtherDepartment() {
        Council council = council("c1", CouncilStatus.NEW, ReviewCouncilLevelEnum.KHOA, dept("d1"));
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        loginAsUser(user("u2", "gv2", dept("d2"), PredefinedRole.TV_HOI_DONG));
        when(councilMemberRepository.existsByCouncil_IdAndUser_Id("c1", "u2")).thenReturn(false);

        AppException ex = assertThrows(AppException.class, () -> councilService.getCouncil("c1"));

        assertEquals(ErrorCode.COUNCIL_ACCESS_DENIED, ex.getErrorCode());
        verify(councilMapper, never()).toCouncilResponse(any(Council.class));
    }

    @Test
    void getCouncil_deniesUnassignedUserEvenInSameDepartment() {
        Council council = council("c1", CouncilStatus.NEW, ReviewCouncilLevelEnum.KHOA, dept("d1"));
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        loginAsUser(user("u2", "gv2", dept("d1"), PredefinedRole.TV_HOI_DONG));
        assertEquals(
                ErrorCode.COUNCIL_ACCESS_DENIED,
                assertThrows(AppException.class, () -> councilService.getCouncil("c1"))
                        .getErrorCode());
    }

    @Test
    void getCouncil_allowsMemberFromOtherDepartment() {
        Council council = council("c1", CouncilStatus.NEW, ReviewCouncilLevelEnum.KHOA, dept("d1"));
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        loginAsUser(user("u3", "gv3", dept("d2"), PredefinedRole.TV_HOI_DONG));
        when(councilMemberRepository.existsByCouncil_IdAndUser_Id("c1", "u3")).thenReturn(true);
        when(councilMapper.toCouncilResponse(any(Council.class)))
                .thenAnswer(
                        inv ->
                                new fit.iuh.innovation.mapper.CouncilMapperImpl()
                                        .toCouncilResponse(inv.getArgument(0)));

        assertDoesNotThrow(() -> councilService.getCouncil("c1"));
        verify(councilMapper).toCouncilResponse(council);
    }

    @Test
    void getCouncil_deniesSchoolRoleWithoutActualMembership() {
        Council council = council("c1", CouncilStatus.NEW, ReviewCouncilLevelEnum.TRUONG, null);
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        loginAsUser(user("u4", "gv4", dept("d2"), PredefinedRole.GIANG_VIEN));
        assertEquals(
                ErrorCode.COUNCIL_ACCESS_DENIED,
                assertThrows(AppException.class, () -> councilService.getCouncil("c1"))
                        .getErrorCode());
    }

    @Test
    void getCouncilResults_deniesUserFromOtherDepartment() {
        Council council =
                council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA, dept("d1"));
        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        loginAsUser(user("u5", "gv5", dept("d2"), "THU_KY"));
        when(councilMemberRepository.existsByCouncil_IdAndUser_Id("c1", "u5")).thenReturn(false);

        AppException ex =
                assertThrows(AppException.class, () -> councilService.getCouncilResults("c1"));

        assertEquals(ErrorCode.COUNCIL_ACCESS_DENIED, ex.getErrorCode());
    }

    // ── Scope QUẢN LÝ (T3.3) ───────────────────────────────────────────────────

    @Test
    void updateCouncil_deniesTruongKhoaOfOtherDepartment() {
        Council council = council("c1", CouncilStatus.NEW, ReviewCouncilLevelEnum.KHOA, dept("d1"));
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        loginAsUser(user("u6", "tk2", dept("d2"), PredefinedRole.QUAN_TRI_VIEN_KHOA));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.updateCouncil(
                                        "c1",
                                        new CouncilUpdateRequest(
                                                "Tên mới", null, CouncilStatus.IN_PROGRESS)));

        assertEquals(ErrorCode.COUNCIL_MANAGE_DENIED, ex.getErrorCode());
        verify(councilRepository, never()).save(any(Council.class));
    }

    @Test
    void updateCouncil_deniesPlainCouncilMember() {
        Council council = council("c1", CouncilStatus.NEW, ReviewCouncilLevelEnum.KHOA, dept("d1"));
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        loginAsUser(user("u7", "gv7", dept("d1"), PredefinedRole.TV_HOI_DONG));

        AppException ex =
                assertThrows(
                        AppException.class,
                        () ->
                                councilService.updateCouncil(
                                        "c1",
                                        new CouncilUpdateRequest(
                                                null, null, CouncilStatus.IN_PROGRESS)));

        assertEquals(ErrorCode.COUNCIL_MANAGE_DENIED, ex.getErrorCode());
    }

    @Test
    void updateCouncil_allowsTruongKhoaOfSameDepartment() {
        Council council = council("c1", CouncilStatus.NEW, ReviewCouncilLevelEnum.KHOA, dept("d1"));
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        loginAsUser(user("u8", "tk1", dept("d1"), PredefinedRole.QUAN_TRI_VIEN_KHOA));
        when(councilRepository.save(any(Council.class))).thenAnswer(i -> i.getArgument(0));
        when(councilMapper.toCouncilResponse(any(Council.class)))
                .thenAnswer(
                        inv ->
                                new fit.iuh.innovation.mapper.CouncilMapperImpl()
                                        .toCouncilResponse(inv.getArgument(0)));

        councilService.updateCouncil(
                "c1", new CouncilUpdateRequest(null, null, CouncilStatus.IN_PROGRESS));

        assertEquals(CouncilStatus.IN_PROGRESS, council.getStatus());
    }

    @Test
    void completeCouncil_deniesTruongKhoaForSchoolCouncil() {
        Council council =
                council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.TRUONG, null);
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        loginAsUser(user("u9", "tk1", dept("d1"), PredefinedRole.QUAN_TRI_VIEN_KHOA));

        AppException ex =
                assertThrows(AppException.class, () -> councilService.completeCouncil("c1"));

        assertEquals(ErrorCode.COUNCIL_MANAGE_DENIED, ex.getErrorCode());
        verify(councilRepository, never()).save(any(Council.class));
    }

    @Test
    void deleteCouncil_deniesOtherDepartmentTruongKhoa() {
        Council council =
                council("c1", CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA, dept("d1"));
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        loginAsUser(user("u10", "tk2", dept("d2"), PredefinedRole.QUAN_TRI_VIEN_KHOA));

        AppException ex =
                assertThrows(AppException.class, () -> councilService.deleteCouncil("c1"));

        assertEquals(ErrorCode.COUNCIL_MANAGE_DENIED, ex.getErrorCode());
        verify(councilRepository, never()).save(any(Council.class));
    }

    // ── Scope tạo hội đồng (T3.3) ──────────────────────────────────────────────

    @Test
    void createDepartmentCouncil_deniesOtherDepartmentCreator() {
        when(departmentRepository.findById("d1")).thenReturn(Optional.of(dept("d1")));
        loginAsUser(user("u11", "tk2", dept("d2"), PredefinedRole.QUAN_TRI_VIEN_KHOA));

        CouncilCreateRequest request =
                new CouncilCreateRequest(
                        null,
                        "Hội đồng mới",
                        null,
                        ReviewCouncilLevelEnum.KHOA,
                        "d1",
                        "round-1",
                        List.of(
                                new CouncilMemberCreateRequest("m1", CouncilRole.CHU_TICH),
                                new CouncilMemberCreateRequest("m2", CouncilRole.THU_KY),
                                new CouncilMemberCreateRequest("m3", CouncilRole.UY_VIEN)));

        AppException ex =
                assertThrows(
                        AppException.class, () -> councilService.createDepartmentCouncil(request));

        assertEquals(ErrorCode.COUNCIL_DEPARTMENT_SCOPE_DENIED, ex.getErrorCode());
        verify(councilRepository, never()).saveAndFlush(any(Council.class));
    }

    @Test
    void createSchoolCouncil_deniesUserWithoutSchoolCouncilRole() {
        loginAsUser(user("u12", "tk1", dept("d1"), PredefinedRole.QUAN_TRI_VIEN_KHOA));

        CouncilCreateRequest request =
                new CouncilCreateRequest(
                        null,
                        "Hội đồng trường",
                        null,
                        ReviewCouncilLevelEnum.TRUONG,
                        null,
                        "round-1",
                        List.of(
                                new CouncilMemberCreateRequest("m1", CouncilRole.CHU_TICH),
                                new CouncilMemberCreateRequest("m2", CouncilRole.THU_KY),
                                new CouncilMemberCreateRequest("m3", CouncilRole.UY_VIEN)));

        AppException ex =
                assertThrows(AppException.class, () -> councilService.createSchoolCouncil(request));

        assertEquals(ErrorCode.COUNCIL_MANAGE_DENIED, ex.getErrorCode());
        verify(councilRepository, never()).saveAndFlush(any(Council.class));
    }

    // ── Scope danh sách + cache key (T3.4) ─────────────────────────────────────

    @Test
    void getCouncils_passesNonGlobalViewerScopeToRepository() {
        loginAsUser(user("u20", "gv20", dept("d5"), PredefinedRole.TV_HOI_DONG));
        when(councilRepository.searchCouncils(
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        anyBoolean(),
                        any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        councilService.getCouncils(null, null, null, null, null, null, Pageable.ofSize(10));

        verify(councilRepository)
                .searchCouncils(
                        isNull(),
                        isNull(),
                        isNull(),
                        isNull(),
                        isNull(),
                        isNull(),
                        eq("u20"),
                        eq(""),
                        eq(false),
                        any(Pageable.class));
    }

    @Test
    void getCouncils_passesGlobalFlagForSystemAdmin() {
        when(userRepository.findByPersonalId("admin"))
                .thenReturn(Optional.of(user("u21", "admin", null, PredefinedRole.ADMIN_ROLE)));
        when(councilRepository.searchCouncils(
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        any(),
                        anyBoolean(),
                        any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        councilService.getCouncils(null, null, null, null, null, null, Pageable.ofSize(10));

        verify(councilRepository)
                .searchCouncils(
                        isNull(),
                        isNull(),
                        isNull(),
                        isNull(),
                        isNull(),
                        isNull(),
                        isNull(),
                        isNull(),
                        eq(true),
                        any(Pageable.class));
    }

    @Test
    void getCouncils_cacheKeyIncludesCurrentUser() throws Exception {
        Method method =
                CouncilServiceImpl.class.getMethod(
                        "getCouncils",
                        String.class,
                        String.class,
                        String.class,
                        String.class,
                        String.class,
                        Boolean.class,
                        Pageable.class);
        Cacheable cacheable = method.getAnnotation(Cacheable.class);

        assertNotNull(cacheable, "getCouncils phải được đánh dấu @Cacheable");
        assertTrue(
                cacheable.key().contains("SecurityContextHolder"),
                "cache key phải chứa principal để không leak dữ liệu giữa các user");
    }

    // ── Global admin vẫn qua mọi scope (T3.2/T3.3) ────────────────────────────

    @Test
    void globalAdmin_canViewOtherDepartmentCouncil() {
        Department other = dept("d9");
        Council council = council("c1", CouncilStatus.NEW, ReviewCouncilLevelEnum.KHOA, other);
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(userRepository.findByPersonalId("admin"))
                .thenReturn(
                        Optional.of(
                                user(
                                        "u30",
                                        "admin",
                                        null,
                                        PredefinedRole.QUAN_TRI_VIEN_QLKH_HTQT)));
        when(councilMapper.toCouncilResponse(any(Council.class)))
                .thenAnswer(
                        inv ->
                                new fit.iuh.innovation.mapper.CouncilMapperImpl()
                                        .toCouncilResponse(inv.getArgument(0)));

        assertDoesNotThrow(() -> councilService.getCouncil("c1"));
        verify(councilMapper).toCouncilResponse(council);
        verify(councilMemberRepository, never())
                .existsByCouncil_IdAndUser_Id(anyString(), anyString());
    }
}
