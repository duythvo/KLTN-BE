package fit.iuh.service;

import fit.iuh.constant.PredefinedRole;
import fit.iuh.dto.request.council.CouncilDecisionRequest;
import fit.iuh.dto.request.council.CouncilScoreRequest;
import fit.iuh.dto.request.council.CouncilUpdateRequest;
import fit.iuh.entity.*;
import fit.iuh.entity.enums.*;
import fit.iuh.exception.AppException;
import fit.iuh.exception.ErrorCode;
import fit.iuh.mapper.CouncilMapper;
import fit.iuh.repository.council.CouncilInnovationRepository;
import fit.iuh.repository.council.CouncilMemberRepository;
import fit.iuh.repository.council.CouncilRepository;
import fit.iuh.repository.council.ReviewScoreRepository;
import fit.iuh.repository.department.DepartmentRepository;
import fit.iuh.repository.innovation.InnovationRepository;
import fit.iuh.repository.innovation.InnovationRoundRepository;
import fit.iuh.repository.user.UserRepository;
import fit.iuh.service.council.impl.CouncilServiceImpl;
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
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Unit test cho Giai đoạn 2: state machine, complete, decision, CRUD điểm, soft delete.
 */
@ExtendWith(MockitoExtension.class)
class CouncilServiceStage2Test {

    @Mock
    private CouncilRepository councilRepository;
    @Mock
    private CouncilMemberRepository councilMemberRepository;
    @Mock
    private CouncilInnovationRepository councilInnovationRepository;
    @Mock
    private ReviewScoreRepository reviewScoreRepository;
    @Mock
    private DepartmentRepository departmentRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private InnovationRepository innovationRepository;
    @Mock
    private InnovationRoundRepository innovationRoundRepository;
    @Mock
    private CouncilMapper councilMapper;

    @InjectMocks
    private CouncilServiceImpl councilService;

    private User currentUser;

    @BeforeEach
    void setUp() {
        currentUser = User.builder().id("u-me").personalId("me").fullName("Tôi")
                .roles(Set.of(Role.builder().name(PredefinedRole.QUAN_TRI_VIEN_HE_THONG).build()))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("me", "pwd"));
        lenient().when(userRepository.findByPersonalId("me")).thenReturn(Optional.of(currentUser));
    }

    private Council council(CouncilStatus status, ReviewCouncilLevelEnum level) {
        var today = fit.iuh.service.innovation.InnovationSchedule.today();
        var start = java.util.Date.from(today.minusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant());
        var end = java.util.Date.from(today.plusDays(1).atStartOfDay(java.time.ZoneOffset.UTC).toInstant());
        var round = InnovationRound.builder().id("r1").innovationRoundStatus(InnovationRoundStatus.OPEN)
                .startDate(start).endDate(end).innovationPhases(Set.of(InnovationPhase.builder()
                        .phaseType(PhaseTypeEnum.SCORING).reviewCouncilLevel(level).startDate(start).endDate(end).build())).build();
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
        return CouncilMember.builder().id("cm-" + user.getId()).council(council).user(user).user(user).role(role).build();
    }

    // ── T2.1: state machine ────────────────────────────────────────────────────

    @Test
    void updateCouncil_rejectsIllegalTransition_NewToCompleted() {
        Council council = council(CouncilStatus.NEW, ReviewCouncilLevelEnum.KHOA);
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));

        AppException ex = assertThrows(AppException.class,
                () -> councilService.updateCouncil("c1",
                        new CouncilUpdateRequest("Tên mới", null, CouncilStatus.COMPLETED)));
        assertEquals(ErrorCode.COUNCIL_STATUS_TRANSITION_INVALID, ex.getErrorCode());
    }

    @Test
    void updateCouncil_rejectsModificationAfterCompleted() {
        when(councilRepository.findDetailById("c1"))
                .thenReturn(Optional.of(council(CouncilStatus.COMPLETED, ReviewCouncilLevelEnum.KHOA)));

        AppException ex = assertThrows(AppException.class,
                () -> councilService.updateCouncil("c1",
                        new CouncilUpdateRequest("Tên mới", null, null)));
        assertEquals(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY, ex.getErrorCode());
    }

    @Test
    void updateCouncil_allowsNewToInProgress() {
        Council council = council(CouncilStatus.NEW, ReviewCouncilLevelEnum.KHOA);
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(councilRepository.save(any(Council.class))).thenAnswer(i -> i.getArgument(0));
        when(councilMapper.toCouncilResponse(any(Council.class))).thenReturn(null);

        councilService.updateCouncil("c1", new CouncilUpdateRequest(null, null, CouncilStatus.IN_PROGRESS));
        assertEquals(CouncilStatus.IN_PROGRESS, council.getStatus());
    }

    @Test
    void updateCouncil_rejectsFinishAtInPast() {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));

        AppException ex = assertThrows(AppException.class,
                () -> councilService.updateCouncil("c1",
                        new CouncilUpdateRequest(null, new java.util.Date(System.currentTimeMillis() - 60_000), null)));
        assertEquals(ErrorCode.COUNCIL_FINISH_AT_INVALID, ex.getErrorCode());
    }

    // ── T2.2: complete ─────────────────────────────────────────────────────────

    @Test
    void complete_rejectsWhenCouncilCancelled() {
        when(councilRepository.findDetailById("c1"))
                .thenReturn(Optional.of(council(CouncilStatus.CANCELLED, ReviewCouncilLevelEnum.KHOA)));

        AppException ex = assertThrows(AppException.class,
                () -> councilService.completeCouncil("c1"));
        assertEquals(ErrorCode.COUNCIL_STATUS_INVALID, ex.getErrorCode());
    }

    @Test
    void complete_rejectsWhenAlreadyCompleted() {
        when(councilRepository.findDetailById("c1"))
                .thenReturn(Optional.of(council(CouncilStatus.COMPLETED, ReviewCouncilLevelEnum.KHOA)));

        AppException ex = assertThrows(AppException.class,
                () -> councilService.completeCouncil("c1"));
        assertEquals(ErrorCode.COUNCIL_STATUS_TRANSITION_INVALID, ex.getErrorCode());
    }

    @Test
    void complete_rejectsWhenNoInnovationAssigned() {
        when(councilRepository.findDetailById("c1"))
                .thenReturn(Optional.of(council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA)));
        when(councilInnovationRepository.findByCouncil_Id("c1")).thenReturn(List.of());

        AppException ex = assertThrows(AppException.class,
                () -> councilService.completeCouncil("c1"));
        assertEquals(ErrorCode.COUNCIL_HAS_NO_INNOVATION, ex.getErrorCode());
    }

    @Test
    void complete_rejectsWhenNotAllMembersScored() {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        User u1 = User.builder().id("u1").build();
        User u2 = User.builder().id("u2").build();
        council.getCouncilMembers().add(member(council, u1, CouncilRole.CHU_TICH));
        council.getCouncilMembers().add(member(council, u2, CouncilRole.THU_KY));
        council.getCouncilMembers().add(member(council, User.builder().id("u3").build(), CouncilRole.UY_VIEN));

        CouncilInnovation ci = CouncilInnovation.builder().id("ci1")
                .council(council)
                .innovation(Innovation.builder().id("i1").build())
                .build();

        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_Id("c1")).thenReturn(List.of(ci));
        when(reviewScoreRepository.countByCouncilMember_Council_IdAndInnovation_Id("c1", "i1")).thenReturn(2L);

        AppException ex = assertThrows(AppException.class,
                () -> councilService.completeCouncil("c1"));
        assertEquals(ErrorCode.COUNCIL_INNOVATION_NOT_ALL_SCORED, ex.getErrorCode());
        assertEquals(CouncilStatus.IN_PROGRESS, council.getStatus());
    }

    @Test
    void complete_succeedsWhenAllScored() {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        council.getCouncilMembers().add(member(council, User.builder().id("u1").build(), CouncilRole.CHU_TICH));
        council.getCouncilMembers().add(member(council, User.builder().id("u2").build(), CouncilRole.THU_KY));
        council.getCouncilMembers().add(member(council, User.builder().id("u3").build(), CouncilRole.UY_VIEN));

        CouncilInnovation ci = CouncilInnovation.builder().id("ci1")
                .council(council)
                .innovation(Innovation.builder().id("i1").build())
                .build();

        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_Id("c1")).thenReturn(List.of(ci));
        when(reviewScoreRepository.countByCouncilMember_Council_IdAndInnovation_Id("c1", "i1")).thenReturn(3L);
        when(councilRepository.save(any(Council.class))).thenAnswer(i -> i.getArgument(0));
        when(councilMapper.toCouncilResponse(any(Council.class))).thenReturn(null);

        councilService.completeCouncil("c1");
        assertEquals(CouncilStatus.COMPLETED, council.getStatus());
    }

    // ── T2.3: decision ─────────────────────────────────────────────────────────

    @Test
    void decision_rejectsWhenCouncilNotCompleted() {
        when(councilRepository.findById("c1"))
                .thenReturn(Optional.of(council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA)));

        AppException ex = assertThrows(AppException.class,
                () -> councilService.decideInnovation("c1", "i1", new CouncilDecisionRequest("APPROVED", null)));
        assertEquals(ErrorCode.COUNCIL_NOT_COMPLETED, ex.getErrorCode());
    }

    @Test
    void decision_rejectsWhenInnovationNotAssigned() {
        when(councilRepository.findById("c1"))
                .thenReturn(Optional.of(council(CouncilStatus.COMPLETED, ReviewCouncilLevelEnum.KHOA)));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1")).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class,
                () -> councilService.decideInnovation("c1", "i1", new CouncilDecisionRequest("APPROVED", null)));
        assertEquals(ErrorCode.INNOVATION_NOT_ASSIGNED_TO_COUNCIL, ex.getErrorCode());
    }

    @Test
    void decision_approveKhoa_setsKhoaApproved() {
        Council council = council(CouncilStatus.COMPLETED, ReviewCouncilLevelEnum.KHOA);
        Innovation innovation = Innovation.builder().id("i1").status(InnovationStatus.PENDING_KHOA_REVIEW).build();

        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(Optional.of(CouncilInnovation.builder().id("ci1").council(council).innovation(innovation).build()));
        when(innovationRepository.findById("i1")).thenReturn(Optional.of(innovation));
        when(innovationRepository.save(any(Innovation.class))).thenAnswer(i -> i.getArgument(0));

        var result = councilService.decideInnovation("c1", "i1", new CouncilDecisionRequest("APPROVED", "Đạt"));

        assertEquals(InnovationStatus.KHOA_APPROVED, innovation.getStatus());
        assertEquals(InnovationStatus.KHOA_APPROVED, result.newStatus());
        assertEquals("APPROVED", result.decision());
    }

    @Test
    void decision_rejectTruong_setsTruongRejected() {
        Council council = council(CouncilStatus.COMPLETED, ReviewCouncilLevelEnum.TRUONG);
        Innovation innovation = Innovation.builder().id("i1").status(InnovationStatus.PENDING_TRUONG_REVIEW).build();

        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(Optional.of(CouncilInnovation.builder().id("ci1").council(council).innovation(innovation).build()));
        when(innovationRepository.findById("i1")).thenReturn(Optional.of(innovation));
        when(innovationRepository.save(any(Innovation.class))).thenAnswer(i -> i.getArgument(0));

        var result = councilService.decideInnovation("c1", "i1", new CouncilDecisionRequest("REJECTED", null));

        assertEquals(InnovationStatus.TRUONG_REJECTED, innovation.getStatus());
        assertEquals(InnovationStatus.TRUONG_REJECTED, result.newStatus());
    }

    @Test
    void decision_rejectsAlreadyDecidedInnovation() {
        Council council = council(CouncilStatus.COMPLETED, ReviewCouncilLevelEnum.KHOA);
        Innovation innovation = Innovation.builder().id("i1").status(InnovationStatus.KHOA_APPROVED).build();

        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(Optional.of(CouncilInnovation.builder().id("ci1").council(council).innovation(innovation).build()));
        when(innovationRepository.findById("i1")).thenReturn(Optional.of(innovation));

        AppException ex = assertThrows(AppException.class,
                () -> councilService.decideInnovation("c1", "i1", new CouncilDecisionRequest("REJECTED", null)));
        assertEquals(ErrorCode.INNOVATION_ALREADY_DECIDED, ex.getErrorCode());
        assertEquals(InnovationStatus.KHOA_APPROVED, innovation.getStatus());
    }

    // ── T2.4/T2.5: update & delete score ───────────────────────────────────────

    private ReviewScore score(Council council, User owner, Innovation innovation) {
        CouncilMember cm = CouncilMember.builder().id("cm-owner").council(council).user(owner).role(CouncilRole.UY_VIEN).build();
        return ReviewScore.builder().id("s1").innovation(innovation).councilMember(cm).actualScore(70).build();
    }

    private void prepareScoreFixture(Council council, ReviewScore score) {
        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(Optional.of(CouncilInnovation.builder().id("ci1").council(council).innovation(score.getInnovation()).build()));
        when(reviewScoreRepository.findById("s1")).thenReturn(Optional.of(score));
        when(userRepository.findByPersonalId("me")).thenReturn(Optional.of(currentUser));
    }

    @Test
    void updateScore_rejectsWhenCouncilCompleted() {
        when(councilRepository.findById("c1"))
                .thenReturn(Optional.of(council(CouncilStatus.COMPLETED, ReviewCouncilLevelEnum.KHOA)));

        AppException ex = assertThrows(AppException.class,
                () -> councilService.updateScore("c1", "i1", "s1", new CouncilScoreRequest(90, null, null)));
        assertEquals(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY, ex.getErrorCode());
    }

    @Test
    void updateScore_rejectsScoreOutOfRange() {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        ReviewScore score = score(council, currentUser, Innovation.builder().id("i1").build());

        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(Optional.of(CouncilInnovation.builder().id("ci1").council(council).innovation(score.getInnovation()).build()));
        when(reviewScoreRepository.findById("s1")).thenReturn(Optional.of(score));

        AppException ex = assertThrows(AppException.class,
                () -> councilService.updateScore("c1", "i1", "s1", new CouncilScoreRequest(150, null, null)));
        assertEquals(ErrorCode.SCORE_OUT_OF_RANGE, ex.getErrorCode());
        verify(userRepository, never()).findByPersonalId(any());
    }

    @Test
    void updateScore_rejectsWhenNotOwner() {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        User other = User.builder().id("u-other").personalId("other").fullName("Người khác").build();
        ReviewScore score = score(council, other, Innovation.builder().id("i1").build());
        prepareScoreFixture(council, score);

        AppException ex = assertThrows(AppException.class,
                () -> councilService.updateScore("c1", "i1", "s1", new CouncilScoreRequest(90, null, null)));
        assertEquals(ErrorCode.SCORE_ACCESS_DENIED, ex.getErrorCode());
        assertEquals(70, score.getActualScore(), "Điểm không được thay đổi khi từ chối");
    }

    @Test
    void updateScore_ownerCanUpdate() {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        ReviewScore score = score(council, currentUser, Innovation.builder().id("i1").build());
        prepareScoreFixture(council, score);
        when(reviewScoreRepository.save(any(ReviewScore.class))).thenAnswer(i -> i.getArgument(0));

        var result = councilService.updateScore("c1", "i1", "s1", new CouncilScoreRequest(95, "Tốt", null));

        assertEquals(95, score.getActualScore());
        assertEquals(95, result.actualScore());
        assertEquals("Tốt", result.scoreLevel());
    }

    @Test
    void deleteScore_allowsOwner() {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        ReviewScore score = score(council, currentUser, Innovation.builder().id("i1").build());
        prepareScoreFixture(council, score);

        councilService.deleteScore("c1", "i1", "s1");
        verify(reviewScoreRepository).delete(score);
    }

    @Test
    void deleteScore_allowsSecretaryOfSameCouncil() {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        User owner = User.builder().id("u-other").personalId("other").fullName("Người khác").build();
        ReviewScore score = score(council, owner, Innovation.builder().id("i1").build());
        prepareScoreFixture(council, score);
        when(councilMemberRepository.findByCouncil_IdAndUser_Id("c1", "u-me"))
                .thenReturn(Optional.of(CouncilMember.builder().id("cm-me").council(council).user(currentUser).role(CouncilRole.THU_KY).build()));

        councilService.deleteScore("c1", "i1", "s1");
        verify(reviewScoreRepository).delete(score);
    }

    @Test
    void deleteScore_deniesPlainMemberForOthersScore() {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        User owner = User.builder().id("u-other").personalId("other").fullName("Người khác").build();
        ReviewScore score = score(council, owner, Innovation.builder().id("i1").build());
        prepareScoreFixture(council, score);
        when(councilMemberRepository.findByCouncil_IdAndUser_Id("c1", "u-me"))
                .thenReturn(Optional.of(CouncilMember.builder().id("cm-me").council(council).user(currentUser).role(CouncilRole.UY_VIEN).build()));

        AppException ex = assertThrows(AppException.class,
                () -> councilService.deleteScore("c1", "i1", "s1"));
        assertEquals(ErrorCode.SCORE_ACCESS_DENIED, ex.getErrorCode());
        verify(reviewScoreRepository, never()).delete(any());
    }

    @Test
    void deleteScore_rejectsWhenCouncilCompleted() {
        when(councilRepository.findById("c1"))
                .thenReturn(Optional.of(council(CouncilStatus.COMPLETED, ReviewCouncilLevelEnum.KHOA)));

        AppException ex = assertThrows(AppException.class,
                () -> councilService.deleteScore("c1", "i1", "s1"));
        assertEquals(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY, ex.getErrorCode());
    }

    // ── T2.6: getInnovationScores ──────────────────────────────────────────────

    @Test
    void getScores_rejectsWhenInnovationNotAssigned() {
        when(councilRepository.findById("c1"))
                .thenReturn(Optional.of(council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA)));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1")).thenReturn(Optional.empty());

        AppException ex = assertThrows(AppException.class,
                () -> councilService.getInnovationScores("c1", "i1"));
        assertEquals(ErrorCode.INNOVATION_NOT_ASSIGNED_TO_COUNCIL, ex.getErrorCode());
    }

    @Test
    void getScores_returnsScoresOfInnovation() {
        Council council = council(CouncilStatus.IN_PROGRESS, ReviewCouncilLevelEnum.KHOA);
        Innovation innovation = Innovation.builder().id("i1").innovationName("Sáng kiến A").build();
        ReviewScore score = score(council, currentUser, innovation);
        score.setActualScore(88);

        when(councilRepository.findById("c1")).thenReturn(Optional.of(council));
        when(councilInnovationRepository.findByCouncil_IdAndInnovation_Id("c1", "i1"))
                .thenReturn(Optional.of(CouncilInnovation.builder().id("ci1").council(council).council(council).innovation(innovation).build()));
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
        council.getCouncilMembers().add(CouncilMember.builder().id("cm-owner").council(council).user(currentUser).role(CouncilRole.UY_VIEN).build());
        council.getCouncilInnovations().add(CouncilInnovation.builder().id("ci1").council(council)
                .innovation(Innovation.builder().id("i1").build()).build());

        when(councilRepository.findDetailById("c1")).thenReturn(Optional.of(council));
        when(councilRepository.save(any(Council.class))).thenAnswer(i -> i.getArgument(0));
        when(councilMapper.toCouncilResponse(any(Council.class))).thenReturn(null);

        councilService.deleteCouncil("c1");

        assertEquals(CouncilStatus.CANCELLED, council.getStatus(), "Soft delete phải chuyển sang CANCELLED");
        assertEquals(1, council.getCouncilMembers().size(), "Thành viên phải được giữ nguyên");
        assertEquals(1, council.getCouncilInnovations().size(), "Phân công phải được giữ nguyên");
        verify(councilInnovationRepository, never()).delete(any());
        verify(reviewScoreRepository, never()).delete(any());
        verify(councilMemberRepository, never()).delete(any());
    }

    @Test
    void deleteCouncil_rejectsWhenCompleted() {
        when(councilRepository.findDetailById("c1"))
                .thenReturn(Optional.of(council(CouncilStatus.COMPLETED, ReviewCouncilLevelEnum.KHOA)));

        AppException ex = assertThrows(AppException.class,
                () -> councilService.deleteCouncil("c1"));
        assertEquals(ErrorCode.COUNCIL_STATUS_TRANSITION_INVALID, ex.getErrorCode());
    }

    @Test
    void deleteCouncil_rejectsWhenAlreadyCancelled() {
        when(councilRepository.findDetailById("c1"))
                .thenReturn(Optional.of(council(CouncilStatus.CANCELLED, ReviewCouncilLevelEnum.KHOA)));

        AppException ex = assertThrows(AppException.class,
                () -> councilService.deleteCouncil("c1"));
        assertEquals(ErrorCode.COUNCIL_STATUS_TRANSITION_INVALID, ex.getErrorCode());
    }

    // ── Hội đồng CANCELLED chặn mọi thao tác ghi ───────────────────────────────

    @Test
    void cancelledCouncil_blocksAssignmentsAndScoring() {
        when(councilRepository.findDetailById("c1"))
                .thenReturn(Optional.of(council(CouncilStatus.CANCELLED, ReviewCouncilLevelEnum.KHOA)));

        AppException ex = assertThrows(AppException.class,
                () -> councilService.addMember("c1",
                        new fit.iuh.dto.request.council.CouncilMemberCreateRequest("u1", CouncilRole.UY_VIEN)));
        assertEquals(ErrorCode.COUNCIL_COMPLETED_CANNOT_MODIFY, ex.getErrorCode());
    }

    @Test
    void roles_usedByCouncilEndpoints_exist() {
        // Smoke: các hằng vai trò dùng trong @PreAuthorize phải tồn tại
        assertEquals("TV_HOI_DONG", PredefinedRole.TV_HOI_DONG);
        assertEquals("CHU_TICH_HD_TRUONG", PredefinedRole.CHU_TICH_HD_TRUONG);
        assertEquals("QUAN_TRI_VIEN_QLKH_HTQT", PredefinedRole.QUAN_TRI_VIEN_QLKH_HTQT);
        assertEquals(Set.of("CHU_TICH", "THU_KY", "UY_VIEN"),
                Set.of(CouncilRole.CHU_TICH.name(), CouncilRole.THU_KY.name(), CouncilRole.UY_VIEN.name()));
    }
}
