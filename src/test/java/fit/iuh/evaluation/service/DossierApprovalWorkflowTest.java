package fit.iuh.evaluation.service;

import fit.iuh.evaluation.dto.ApproveBatchResultDto;
import fit.iuh.evaluation.dto.PartyCellReviewRequestDto;
import fit.iuh.evaluation.dto.PersonalEvaluationRequestDto;
import fit.iuh.evaluation.dto.PersonalEvaluationResponseDto;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.PartyCell;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.EvaluationFormType;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.policy.DossierWindowPolicy;
import fit.iuh.evaluation.policy.EvaluationAccessPolicy;
import fit.iuh.evaluation.repository.DisciplineRecordRepository;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.repository.MonthlyRatingRepository;
import fit.iuh.evaluation.repository.PartyCellRepository;
import fit.iuh.evaluation.repository.PartyCellReviewRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.evaluation.service.impl.PersonalEvaluationServiceImpl;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.repository.user.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Date;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * Quy trình GĐ1 kê khai → GĐ2 chi bộ nhận xét + duyệt → GĐ3 họp bình xét, với phạm vi quyền thật
 * ({@link EvaluationAccessPolicy}) và vai trò đăng nhập thật.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
@DisplayName("Khóa kê khai, duyệt hồ sơ & phạm vi quyền")
class DossierApprovalWorkflowTest {

    private static final long DAY = 24L * 3600 * 1000;
    private static final String CELL = "cell-cntt";

    @Mock PersonalEvaluationRepository evaluationRepository;
    @Mock EvaluationPeriodRepository periodRepository;
    @Mock PartyCellReviewRepository partyReviewRepository;
    @Mock UserRepository userRepository;
    @Mock EvaluationEligibilityService eligibilityService;
    @Mock DisciplineRecordRepository disciplineRecordRepository;
    @Mock MonthlyRatingRepository monthlyRatingRepository;
    @Mock PartyCellRepository partyCellRepository;
    @Mock fit.iuh.evaluation.repository.EvaluationActionLogRepository actionLogs;

    private static final String SIG = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=";

    PersonalEvaluationServiceImpl service;

    EvaluationPeriod period;
    Department cntt;
    Department kt;
    User head;       // trưởng khoa CNTT (departments.head_user_id)
    User deputy;     // phó khoa CNTT, có quyền duyệt nhưng không phải trưởng đơn vị
    User staff;      // giảng viên CNTT
    User otherHead;  // trưởng khoa Kế toán
    User secretary;  // bí thư chi bộ CNTT

    @BeforeEach
    void setUp() {
        service = new PersonalEvaluationServiceImpl(evaluationRepository, periodRepository, partyReviewRepository, userRepository,
                eligibilityService, disciplineRecordRepository, monthlyRatingRepository, null,
                new EvaluationAccessPolicy(partyCellRepository, userRepository), actionLogs);

        long now = System.currentTimeMillis();
        // Mặc định: đang ở GĐ2 (đã qua hạn cá nhân, chưa tới hạn duyệt)
        period = EvaluationPeriod.builder().id("p1").academicYear("2026-2027").name("Đợt 2026-2027")
                .startDate(new Date(now - 30 * DAY))
                .personalDeadline(new Date(now - DAY))
                .reviewDeadline(new Date(now + 3 * DAY))
                .unitDeadline(new Date(now + 7 * DAY))
                .endDate(new Date(now + 10 * DAY))
                .status(PeriodStatus.OPEN).build();
        cntt = Department.builder().id("d-cntt").departmentName("Khoa CNTT").headUserId("u-head").build();
        kt = Department.builder().id("d-kt").departmentName("Khoa Kế toán").headUserId("u-kt").build();
        head = user("u-head", "TK01", "Trưởng khoa", cntt);
        deputy = user("u-dep", "PK01", "Phó khoa", cntt);
        staff = user("u-gv", "GV01", "Giảng viên A", cntt);
        otherHead = user("u-kt", "TK02", "Trưởng khoa KT", kt);
        secretary = user("u-bt", "BT01", "Bí thư CNTT", cntt);
        secretary.setPartyCellId(CELL);

        when(userRepository.findAllById(any())).thenAnswer(i -> {
            List<User> all = List.of(head, deputy, staff, otherHead, secretary);
            Iterable<?> ids = i.getArgument(0);
            List<Object> wanted = new java.util.ArrayList<>(); ids.forEach(wanted::add);
            return all.stream().filter(u -> wanted.contains(u.getId())).toList();
        });
        when(periodRepository.findById("p1")).thenReturn(Optional.of(period));
        when(evaluationRepository.save(any(PersonalEvaluation.class))).thenAnswer(i -> i.getArgument(0));
        when(partyCellRepository.findBySecretaryId(any())).thenReturn(List.of());
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private User user(String id, String pid, String name, Department dept) {
        User u = User.builder().id(id).personalId(pid).fullName(name).department(dept).build();
        when(userRepository.findByPersonalId(pid)).thenReturn(Optional.of(u));
        when(userRepository.findById(id)).thenReturn(Optional.of(u));
        return u;
    }

    private static void login(User u, String... roles) {
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken(u.getPersonalId(), "x", roles));
    }

    private PersonalEvaluation dossier(String id, User owner, PersonalEvaluationStatus status, boolean manager, boolean partyMember) {
        PersonalEvaluation e = PersonalEvaluation.builder().id(id).period(period).userId(owner.getId())
                .status(status).isManager(manager).isPartyMember(partyMember).partyCellId(partyMember ? CELL : null)
                .selfRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU).build();
        when(evaluationRepository.findById(id)).thenReturn(Optional.of(e));
        return e;
    }

    private PersonalEvaluationRequestDto request() {
        return PersonalEvaluationRequestDto.builder().periodId("p1").formType(EvaluationFormType.MAU_01_VIEN_CHUC)
                .selfRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU).registeredTitles(List.of()).isProxy(false).signatureUrl(SIG).build();
    }

    @Nested
    @DisplayName("Khóa kê khai theo mốc hạn")
    class EditLock {

        @Test
        @DisplayName("Hồ sơ nháp: sau hạn cá nhân không lưu nháp được nữa")
        void draftLockedAfterPersonalDeadline() {
            login(staff, "ROLE_GIANG_VIEN");
            PersonalEvaluation draft = dossier("e1", staff, PersonalEvaluationStatus.DRAFT, false, false);
            when(evaluationRepository.findByPeriodIdAndUserId("p1", "u-gv")).thenReturn(Optional.of(draft));

            assertThatThrownBy(() -> service.saveDraft(request(), "GV01"))
                    .isInstanceOf(AppException.class).hasMessageContaining("hết hạn nộp hồ sơ cá nhân");
            verify(evaluationRepository, never()).save(any());
        }

        @Test
        @DisplayName("Hồ sơ bị trả về: sau hạn cá nhân vẫn nộp lại được (đến hạn duyệt), phải duyệt lại")
        void returnedCanBeResubmittedUntilReviewDeadline() {
            login(staff, "ROLE_GIANG_VIEN");
            PersonalEvaluation returned = dossier("e1", staff, PersonalEvaluationStatus.RETURNED, false, false);
            returned.setApprovedAt(new Date());
            when(evaluationRepository.findByPeriodIdAndUserId("p1", "u-gv")).thenReturn(Optional.of(returned));

            PersonalEvaluationResponseDto res = service.submitEvaluation(request(), "GV01");

            assertThat(res.getStatus()).isEqualTo(PersonalEvaluationStatus.SUBMITTED);
            assertThat(returned.getApprovedAt()).isNull();
            assertThat(res.getEditable()).isFalse();
        }

        @Test
        @DisplayName("Nộp không có chữ ký (gọi thẳng API) bị từ chối; nộp lại sau khi bị trả về ghi lịch sử RESUBMITTED")
        void signatureRequiredAndResubmitLogged() {
            login(staff, "ROLE_GIANG_VIEN");
            period.setPersonalDeadline(new Date(System.currentTimeMillis() + DAY));
            PersonalEvaluation draft = dossier("e1", staff, PersonalEvaluationStatus.DRAFT, false, false);
            when(evaluationRepository.findByPeriodIdAndUserId("p1", "u-gv")).thenReturn(Optional.of(draft));
            PersonalEvaluationRequestDto unsigned = request();
            unsigned.setSignatureUrl(null);
            assertThatThrownBy(() -> service.submitEvaluation(unsigned, "GV01"))
                    .isInstanceOf(AppException.class).hasMessageContaining("phải có chữ ký");

            draft.setStatus(PersonalEvaluationStatus.RETURNED);
            service.submitEvaluation(request(), "GV01");
            org.mockito.ArgumentCaptor<fit.iuh.evaluation.entity.EvaluationActionLog> log =
                    org.mockito.ArgumentCaptor.forClass(fit.iuh.evaluation.entity.EvaluationActionLog.class);
            verify(actionLogs).save(log.capture());
            assertThat(log.getValue().getAction()).isEqualTo(fit.iuh.evaluation.entity.EvaluationActionLog.Action.RESUBMITTED);
            assertThat(log.getValue().getActorPersonalId()).isEqualTo("GV01");
        }

        @Test
        @DisplayName("Hồ sơ bị trả về: sau hạn duyệt (danh sách đã chốt) không nộp lại được")
        void returnedLockedAfterReviewDeadline() {
            login(staff, "ROLE_GIANG_VIEN");
            period.setReviewDeadline(new Date(System.currentTimeMillis() - 1000));
            PersonalEvaluation returned = dossier("e1", staff, PersonalEvaluationStatus.RETURNED, false, false);
            when(evaluationRepository.findByPeriodIdAndUserId("p1", "u-gv")).thenReturn(Optional.of(returned));

            assertThatThrownBy(() -> service.submitEvaluation(request(), "GV01"))
                    .isInstanceOf(AppException.class).hasMessageContaining("danh sách bình xét đã chốt");
        }

        @Test
        @DisplayName("DTO trả cờ editable + lý do khóa để frontend khóa form")
        void responseCarriesEditableFlag() {
            login(staff, "ROLE_GIANG_VIEN");
            PersonalEvaluation draft = dossier("e1", staff, PersonalEvaluationStatus.DRAFT, false, false);
            when(evaluationRepository.findByPeriodIdAndUserId("p1", "u-gv")).thenReturn(Optional.of(draft));

            PersonalEvaluationResponseDto res = service.getMyEvaluation("p1", "GV01");

            assertThat(res.getEditable()).isFalse();
            assertThat(res.getEditLockReason()).contains("hết hạn nộp hồ sơ cá nhân");
            assertThat(res.getReviewDeadline()).isEqualTo(period.getReviewDeadline());
        }

        @Test
        @DisplayName("Không sinh hồ sơ nháp cho tài khoản không thuộc diện đánh giá, hay ở đợt không mở")
        void noDraftForNonSubjectOrClosedPeriod() {
            login(staff, "ROLE_GIANG_VIEN");
            when(evaluationRepository.findByPeriodIdAndUserId("p1", "u-gv")).thenReturn(Optional.empty());

            staff.setIsEvaluationSubject(false);
            assertThatThrownBy(() -> service.getMyEvaluation("p1", "GV01"))
                    .isInstanceOf(AppException.class).hasMessageContaining("không thuộc diện đánh giá");

            staff.setIsEvaluationSubject(true);
            period.setStatus(PeriodStatus.CLOSED);
            assertThatThrownBy(() -> service.getMyEvaluation("p1", "GV01"))
                    .isInstanceOf(AppException.class).hasMessageContaining("chưa mở hoặc đã đóng");
            verify(evaluationRepository, never()).save(any());
        }
    }

    @Nested
    @DisplayName("Duyệt hồ sơ")
    class Approval {

        @Test
        @DisplayName("Trưởng khoa duyệt hồ sơ giảng viên (không phải quản lý Đảng viên) → UNIT_APPROVED")
        void approveSubmitted() {
            login(head, "ROLE_QUAN_TRI_VIEN_KHOA");
            PersonalEvaluation e = dossier("e1", staff, PersonalEvaluationStatus.SUBMITTED, false, false);

            PersonalEvaluationResponseDto res = service.approveEvaluation("e1", "TK01");

            assertThat(res.getStatus()).isEqualTo(PersonalEvaluationStatus.UNIT_APPROVED);
            assertThat(e.getApprovedBy()).isEqualTo("TK01");
            assertThat(res.getReturnable()).isTrue();
        }

        @Test
        @DisplayName("Đảng viên KHÔNG giữ chức vụ quản lý: không cần chi bộ nhận xét, duyệt được ngay")
        void partyMemberWithoutManagerRoleNoPartyReview() {
            login(head, "ROLE_QUAN_TRI_VIEN_KHOA");
            dossier("e1", staff, PersonalEvaluationStatus.SUBMITTED, false, true);

            assertThat(service.approveEvaluation("e1", "TK01").getStatus()).isEqualTo(PersonalEvaluationStatus.UNIT_APPROVED);
        }

        @Test
        @DisplayName("Viên chức quản lý là Đảng viên: chưa có nhận xét chi bộ thì không duyệt được")
        void managerPartyMemberNeedsPartyReview() {
            login(head, "ROLE_QUAN_TRI_VIEN_KHOA");
            dossier("e1", deputy, PersonalEvaluationStatus.SUBMITTED, true, true);

            assertThatThrownBy(() -> service.approveEvaluation("e1", "TK01"))
                    .isInstanceOf(AppException.class).hasMessageContaining("Chờ chi bộ nhận xét");
        }

        @Test
        @DisplayName("Sau hạn duyệt: danh sách đã chốt, không duyệt / trả về được nữa")
        void noApproveOrReturnAfterReviewDeadline() {
            login(head, "ROLE_QUAN_TRI_VIEN_KHOA");
            period.setReviewDeadline(new Date(System.currentTimeMillis() - 1000));
            dossier("e1", staff, PersonalEvaluationStatus.SUBMITTED, false, false);

            assertThatThrownBy(() -> service.approveEvaluation("e1", "TK01"))
                    .isInstanceOf(AppException.class).hasMessageContaining("danh sách bình xét đã chốt");
            assertThatThrownBy(() -> service.returnEvaluation("e1", "Thiếu minh chứng", "TK01"))
                    .isInstanceOf(AppException.class).hasMessageContaining("danh sách bình xét đã chốt");
        }

        @Test
        @DisplayName("Trưởng khoa đơn vị khác không duyệt / không trả về được")
        void otherUnitHeadOutOfScope() {
            login(otherHead, "ROLE_QUAN_TRI_VIEN_KHOA");
            dossier("e1", staff, PersonalEvaluationStatus.SUBMITTED, false, false);

            assertThatThrownBy(() -> service.approveEvaluation("e1", "TK02"))
                    .isInstanceOf(AppException.class).hasMessageContaining("thuộc đơn vị của mình");
            assertThatThrownBy(() -> service.returnEvaluation("e1", "x", "TK02"))
                    .isInstanceOf(AppException.class).hasMessageContaining("Không có quyền trả về");
        }

        @Test
        @DisplayName("Trưởng đơn vị tự rà soát và duyệt hồ sơ của chính mình")
        void unitHeadApprovesOwnDossier() {
            login(head, "ROLE_QUAN_TRI_VIEN_KHOA");
            dossier("e-head", head, PersonalEvaluationStatus.SUBMITTED, true, false);

            assertThat(service.approveEvaluation("e-head", "TK01").getStatus()).isEqualTo(PersonalEvaluationStatus.UNIT_APPROVED);
            verify(actionLogs).save(org.mockito.ArgumentMatchers.argThat(l -> l.getAction() == fit.iuh.evaluation.entity.EvaluationActionLog.Action.APPROVED
                    && l.getNote() != null && l.getNote().contains("tự rà soát")));
        }

        @Test
        @DisplayName("Trưởng đơn vị là Đảng viên: vẫn phải chờ chi bộ nhận xét trước khi tự duyệt")
        void unitHeadPartyMemberWaitsForPartyReview() {
            login(head, "ROLE_QUAN_TRI_VIEN_KHOA");
            dossier("e-head", head, PersonalEvaluationStatus.SUBMITTED, true, true);

            assertThatThrownBy(() -> service.approveEvaluation("e-head", "TK01"))
                    .isInstanceOf(AppException.class).hasMessageContaining("Chờ chi bộ nhận xét");
        }

        @Test
        @DisplayName("Người không phải trưởng đơn vị (phó khoa, admin) không tự duyệt / tự trả về hồ sơ của mình")
        void nonHeadCannotSelfHandle() {
            login(deputy, "ROLE_TRUONG_DON_VI", "ROLE_ADMIN");
            dossier("e-dep", deputy, PersonalEvaluationStatus.SUBMITTED, true, false);

            assertThatThrownBy(() -> service.approveEvaluation("e-dep", "PK01"))
                    .isInstanceOf(AppException.class).hasMessageContaining("Không thể tự duyệt");
            assertThatThrownBy(() -> service.returnEvaluation("e-dep", "x", "PK01"))
                    .isInstanceOf(AppException.class).hasMessageContaining("Không thể tự trả về");
        }

        @Test
        @DisplayName("Trưởng đơn vị tự trả về hồ sơ của mình để sửa (trước hạn duyệt)")
        void unitHeadReturnsOwnDossier() {
            login(head, "ROLE_QUAN_TRI_VIEN_KHOA");
            dossier("e-head", head, PersonalEvaluationStatus.SUBMITTED, true, false);

            assertThat(service.returnEvaluation("e-head", "Sửa tiêu chí 5", "TK01").getStatus())
                    .isEqualTo(PersonalEvaluationStatus.RETURNED);
        }

        @Test
        @DisplayName("Trả về hồ sơ đã duyệt (trước hạn duyệt): về RETURNED, bỏ dấu duyệt")
        void returnApprovedDossier() {
            login(head, "ROLE_QUAN_TRI_VIEN_KHOA");
            PersonalEvaluation e = dossier("e1", staff, PersonalEvaluationStatus.UNIT_APPROVED, false, false);
            e.setApprovedAt(new Date());

            PersonalEvaluationResponseDto res = service.returnEvaluation("e1", "Sai số liệu", "TK01");
            verify(actionLogs).save(org.mockito.ArgumentMatchers.argThat(l -> l.getAction() == fit.iuh.evaluation.entity.EvaluationActionLog.Action.RETURNED
                    && "Sai số liệu".equals(l.getNote()) && "TK01".equals(l.getActorPersonalId())));

            assertThat(res.getStatus()).isEqualTo(PersonalEvaluationStatus.RETURNED);
            assertThat(e.getApprovedAt()).isNull();
            assertThat(res.getEditable()).isTrue();
        }

        @Test
        @DisplayName("Duyệt hàng loạt: bỏ qua kèm lý do (chờ chi bộ, tự duyệt của người không phải trưởng đơn vị, không tồn tại)")
        void batchApproveSkipsWithReasons() {
            login(head, "ROLE_QUAN_TRI_VIEN_KHOA");
            PersonalEvaluation ok = dossier("e1", staff, PersonalEvaluationStatus.SUBMITTED, false, false);
            PersonalEvaluation waitingParty = dossier("e2", deputy, PersonalEvaluationStatus.SUBMITTED, true, true);
            when(evaluationRepository.findAllById(anyList())).thenReturn(List.of(ok, waitingParty));

            ApproveBatchResultDto res = service.approveEvaluations(List.of("e1", "e2", "e-missing"), "TK01");

            assertThat(res.getApprovedIds()).containsExactly("e1");
            assertThat(res.getSkipped()).extracting(ApproveBatchResultDto.Skipped::evaluationId)
                    .containsExactlyInAnyOrder("e2", "e-missing");
            assertThat(waitingParty.getStatus()).isEqualTo(PersonalEvaluationStatus.SUBMITTED);
        }
    }

    @Nested
    @DisplayName("Phạm vi xem")
    class ViewScope {

        @Test
        @DisplayName("Lãnh đạo đơn vị khác không xem được danh sách / chi tiết hồ sơ; toàn trường thì được")
        void departmentScope() {
            dossier("e1", staff, PersonalEvaluationStatus.SUBMITTED, false, false);
            login(otherHead, "ROLE_QUAN_TRI_VIEN_KHOA");
            assertThatThrownBy(() -> service.getEvaluationsByDepartment("p1", "d-cntt", "TK02"))
                    .isInstanceOf(AppException.class).hasMessageContaining("thuộc đơn vị của mình");
            assertThatThrownBy(() -> service.getEvaluationById("e1", "TK02")).isInstanceOf(AppException.class);

            login(otherHead, "ROLE_ADMIN_TCHC");
            when(userRepository.findByDepartment_Id("d-cntt")).thenReturn(List.of(staff));
            when(evaluationRepository.findByPeriodIdAndUserIdIn(eq("p1"), anyList())).thenReturn(List.of());
            assertThat(service.getEvaluationsByDepartment("p1", "d-cntt", "TK02")).isEmpty();
        }

        @Test
        @DisplayName("Danh sách của đơn vị: nút Duyệt trên hồ sơ của chính mình chỉ bật cho trưởng đơn vị")
        void actorFlagsInDepartmentList() {
            PersonalEvaluation own = dossier("e-dep", deputy, PersonalEvaluationStatus.SUBMITTED, false, false);
            login(deputy, "ROLE_TRUONG_DON_VI");
            when(userRepository.findByDepartment_Id("d-cntt")).thenReturn(List.of(deputy));
            when(evaluationRepository.findByPeriodIdAndUserIdIn(eq("p1"), anyList())).thenReturn(List.of(own));

            PersonalEvaluationResponseDto row = service.getEvaluationsByDepartment("p1", "d-cntt", "PK01").getFirst();
            assertThat(row.getApprovable()).isFalse();
            assertThat(row.getApproveBlockReason()).contains("Không thể tự duyệt");
            assertThat(row.getReturnable()).isFalse();
        }

        @Test
        @DisplayName("Bí thư chỉ thấy viên chức quản lý là Đảng viên của chi bộ mình; tham số ALL bị bỏ qua")
        void partyListScopedToOwnCell() {
            login(secretary, "ROLE_BI_THU_CHI_BO");
            PersonalEvaluation mgr = dossier("e-m", deputy, PersonalEvaluationStatus.SUBMITTED, true, true);
            PersonalEvaluation plainMember = dossier("e-p", staff, PersonalEvaluationStatus.SUBMITTED, false, true);
            when(evaluationRepository.findByPeriodIdAndPartyCellIdIn(eq("p1"), anyCollection())).thenReturn(List.of(mgr, plainMember));

            List<PersonalEvaluationResponseDto> list = service.getEvaluationsForPartyCell("p1", "ALL", "BT01");

            assertThat(list).extracting(PersonalEvaluationResponseDto::getId).containsExactly("e-m");
            verify(evaluationRepository, never()).findByPeriodId(any());
        }
    }

    @Nested
    @DisplayName("Phạm vi dữ liệu cấp đơn vị (đánh giá đơn vị, hồ sơ thi đua, bỏ phiếu)")
    class DepartmentScope {

        private final EvaluationAccessPolicy policy() { return new EvaluationAccessPolicy(partyCellRepository, userRepository); }

        @Test
        @DisplayName("Trưởng khoa / thư ký chỉ thao tác đơn vị mình; toàn trường và hội đồng trường thì mọi đơn vị")
        void requireDepartment() {
            login(otherHead, "ROLE_QUAN_TRI_VIEN_KHOA");
            assertThatThrownBy(() -> policy().requireDepartment("d-cntt"))
                    .isInstanceOf(AppException.class).hasMessageContaining("đơn vị mình");
            policy().requireDepartment("d-kt");

            login(otherHead, "ROLE_THU_KY");
            assertThatThrownBy(() -> policy().requireDepartment("d-cntt")).isInstanceOf(AppException.class);

            login(otherHead, "ROLE_ADMIN_TCHC");
            policy().requireDepartment("d-cntt");
            login(otherHead, "ROLE_TV_HOI_DONG_TRUONG");
            policy().requireDepartment("d-cntt");
        }
    }

    @Nested
    @DisplayName("Chi bộ nhận xét (Mẫu 03)")
    class PartyReview {

        private PartyCellReviewRequestDto review(String evaluationId) {
            return PartyCellReviewRequestDto.builder().evaluationId(evaluationId)
                    .politicalMoralAssessment("Tốt").politicalIdeology("Tốt").ethicsLifestyle("Tốt").disciplineAwareness("Tốt").workStyle("Tốt").signatureUrl(SIG).build();
        }

        @Test
        @DisplayName("Bí thư nhận xét quản lý là Đảng viên của chi bộ mình → PARTY_REVIEWED")
        void secretaryReviewsOwnCell() {
            login(secretary, "ROLE_BI_THU_CHI_BO");
            PersonalEvaluation e = dossier("e-m", deputy, PersonalEvaluationStatus.SUBMITTED, true, true);
            when(partyReviewRepository.findByEvaluation_Id("e-m")).thenReturn(Optional.empty());
            when(partyReviewRepository.save(any())).thenAnswer(i -> i.getArgument(0));

            service.submitPartyCellReview(review("e-m"), "BT01");
            assertThat(e.getStatus()).isEqualTo(PersonalEvaluationStatus.PARTY_REVIEWED);
        }

        @Test
        @DisplayName("Không nhận xét: chi bộ khác, Đảng viên không giữ chức vụ quản lý, hoặc chính mình")
        void blockedCases() {
            User otherSecretary = user("u-bt2", "BT02", "Bí thư KT", kt);
            otherSecretary.setPartyCellId("cell-kt");
            login(otherSecretary, "ROLE_BI_THU_CHI_BO");
            dossier("e-m", deputy, PersonalEvaluationStatus.SUBMITTED, true, true);
            assertThatThrownBy(() -> service.submitPartyCellReview(review("e-m"), "BT02"))
                    .isInstanceOf(AppException.class).hasMessageContaining("chi bộ của mình");

            login(secretary, "ROLE_BI_THU_CHI_BO");
            dossier("e-p", staff, PersonalEvaluationStatus.SUBMITTED, false, true);
            assertThatThrownBy(() -> service.submitPartyCellReview(review("e-p"), "BT01"))
                    .isInstanceOf(AppException.class).hasMessageContaining("viên chức quản lý là Đảng viên");

            PersonalEvaluation self = dossier("e-self", secretary, PersonalEvaluationStatus.SUBMITTED, true, true);
            assertThatThrownBy(() -> service.submitPartyCellReview(review("e-self"), "BT01"))
                    .isInstanceOf(AppException.class).hasMessageContaining("Không thể tự nhận xét");
            assertThat(self.getStatus()).isEqualTo(PersonalEvaluationStatus.SUBMITTED);
        }

        @Test
        @DisplayName("Bí thư là người phụ trách (secretary_id) cũng thấy chi bộ đó dù không gán party_cell_id")
        void secretaryByPartyCellRecord() {
            User bt = user("u-bt3", "BT03", "Bí thư phụ trách", cntt);
            when(partyCellRepository.findBySecretaryId("u-bt3")).thenReturn(List.of(PartyCell.builder().id(CELL).code("CB").name("CB").build()));
            login(bt, "ROLE_BI_THU_CHI_BO");
            PersonalEvaluation e = dossier("e-m", deputy, PersonalEvaluationStatus.SUBMITTED, true, true);
            when(partyReviewRepository.findByEvaluation_Id("e-m")).thenReturn(Optional.empty());
            when(partyReviewRepository.save(any())).thenAnswer(i -> i.getArgument(0));

            service.submitPartyCellReview(review("e-m"), "BT03");
            assertThat(e.getStatus()).isEqualTo(PersonalEvaluationStatus.PARTY_REVIEWED);
        }
    }

    @Nested
    @DisplayName("DossierWindowPolicy")
    class Policy {

        @Test
        @DisplayName("Đợt cũ chưa có hạn duyệt: dùng hạn đơn vị")
        void legacyPeriodFallsBackToUnitDeadline() {
            period.setReviewDeadline(null);
            assertThat(DossierWindowPolicy.reviewDeadline(period)).isEqualTo(period.getUnitDeadline());
        }

        @Test
        @DisplayName("Danh sách chỉ chốt khi qua hạn duyệt")
        void listFrozenOnlyAfterReviewDeadline() {
            Date now = new Date();
            assertThat(DossierWindowPolicy.isListFrozen(period, now)).isFalse();
            period.setReviewDeadline(new Date(now.getTime() - 1));
            assertThat(DossierWindowPolicy.isListFrozen(period, now)).isTrue();
        }

        @Test
        @DisplayName("Câu báo thời hạn luôn theo giờ Việt Nam")
        void formatUsesVietnamTime() {
            // 10:00 UTC ngày 10/7/2026 = 17:00 giờ Việt Nam (hạn nộp cá nhân điển hình)
            assertThat(DossierWindowPolicy.format(Date.from(java.time.Instant.parse("2026-07-10T10:00:00Z")))).isEqualTo("17:00 10/07/2026");
        }
    }
}
