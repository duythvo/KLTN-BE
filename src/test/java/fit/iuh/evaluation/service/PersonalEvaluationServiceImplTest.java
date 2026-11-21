package fit.iuh.evaluation.service;

import fit.iuh.evaluation.dto.PersonalEligibilitySummaryDto;
import fit.iuh.evaluation.engine.dto.EligibilityResult;
import fit.iuh.evaluation.engine.dto.PersonalEvaluationSnapshot;
import fit.iuh.evaluation.engine.enums.AwardTitle;
import fit.iuh.evaluation.engine.enums.CstdcsBasis;
import fit.iuh.evaluation.dto.PartyCellReviewRequestDto;
import fit.iuh.evaluation.dto.PartyCellReviewResponseDto;
import fit.iuh.evaluation.dto.PersonalEvaluationRequestDto;
import fit.iuh.evaluation.dto.PersonalEvaluationResponseDto;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.EvaluationFormType;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.repository.PartyCellReviewRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.evaluation.service.impl.PersonalEvaluationServiceImpl;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Kiểm thử Nghiệp vụ Đánh giá Cá nhân (PersonalEvaluationService - Module 1)")
class PersonalEvaluationServiceImplTest {

    private static final String SIG = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNkYAAAAAYAAjCB0C8AAAAASUVORK5CYII=";

    @Mock
    private PersonalEvaluationRepository evaluationRepository;

    @Mock
    private EvaluationPeriodRepository periodRepository;

    @Mock
    private PartyCellReviewRepository partyReviewRepository;

    @Mock
    private UserRepository userRepository;


    @Mock
    private EvaluationEligibilityService eligibilityService;

    @Mock
    private fit.iuh.evaluation.repository.DisciplineRecordRepository disciplineRecordRepository;

    @Mock
    private fit.iuh.evaluation.repository.MonthlyRatingRepository monthlyRatingRepository;

    @Mock
    private fit.iuh.evaluation.policy.EvaluationAccessPolicy access;

    private void givenRatedMonths(int count) {
        List<fit.iuh.evaluation.entity.MonthlyRating> ratings = new java.util.ArrayList<>();
        for (int m = 1; m <= count; m++)
            ratings.add(fit.iuh.evaluation.entity.MonthlyRating.builder().userId("user-uuid-1").month(m).year(2026).build());
        org.mockito.Mockito.lenient().when(monthlyRatingRepository.findByUserIdAndPeriodIdOrderByMonthAsc("user-uuid-1", "period-2026-2027"))
                .thenReturn(ratings);
    }

    /** Giả lập kết quả Eligibility Engine: danh sách lý do rỗng = ELIGIBLE. */
    private void givenEligibility(List<String> ldttFailed, List<String> cstdcsFailed) {
        PersonalEligibilitySummaryDto summary = PersonalEligibilitySummaryDto.builder()
                .snapshot(PersonalEvaluationSnapshot.builder().build())
                .ldttResult(EligibilityResult.of(AwardTitle.TITLE_LDTT_CN, ldttFailed, List.of(), Map.of(), null))
                .cstdcsResult(EligibilityResult.of(AwardTitle.TITLE_CSTDCS, cstdcsFailed, List.of(), Map.of(), CstdcsBasis.EXCELLENT))
                .build();
        lenient().when(eligibilityService.evaluatePersonalEligibility(anyString(), anyString(), any())).thenReturn(summary);
    }

    private PersonalEvaluation givenExistingDraft() {
        lenient().when(userRepository.findByPersonalId("CB001")).thenReturn(Optional.of(employee));
        when(periodRepository.findById("period-2026-2027")).thenReturn(Optional.of(period));
        when(userRepository.findById("user-uuid-1")).thenReturn(Optional.of(employee));
        PersonalEvaluation existing = PersonalEvaluation.builder()
                .id("eval-uuid-1").period(period).userId(employee.getId())
                .status(PersonalEvaluationStatus.DRAFT).build();
        when(evaluationRepository.findByPeriodIdAndUserId("period-2026-2027", "user-uuid-1"))
                .thenReturn(Optional.of(existing));
        return existing;
    }

    private PersonalEvaluationRequestDto.PersonalEvaluationRequestDtoBuilder request(List<String> titles) {
        return PersonalEvaluationRequestDto.builder()
                .periodId("period-2026-2027")
                .formType(EvaluationFormType.MAU_01_VIEN_CHUC)
                .selfRating(AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU)
                .registeredTitles(titles)
                .signatureUrl(SIG)
                .isProxy(false);
    }

    @InjectMocks
    private PersonalEvaluationServiceImpl evaluationService;

    private EvaluationPeriod period;
    private User employee;
    private Department department;

    @BeforeEach
    void setUp() {
        department = Department.builder()
                .id("dept-cntt")
                .departmentName("Khoa Công nghệ Thông tin")
                .build();

        employee = User.builder()
                .id("user-uuid-1")
                .personalId("CB001")
                .fullName("TS. Nguyễn Văn Giảng")
                .department(department)
                .isManager(true)
                .isPartyMember(true)
                .partyCellId("cell-cntt")
                .build();

        Calendar cal = Calendar.getInstance();
        cal.add(Calendar.DAY_OF_MONTH, 10); // Hạn chót còn 10 ngày nữa

        period = EvaluationPeriod.builder()
                .id("period-2026-2027")
                .academicYear("2026-2027")
                .name("Đợt đánh giá 2026-2027")
                .startDate(new Date())
                .personalDeadline(cal.getTime())
                .unitDeadline(cal.getTime())
                .endDate(cal.getTime())
                .status(PeriodStatus.OPEN)
                .build();
    }

    @Test
    @DisplayName("Lấy hồ sơ cá nhân: Tự động khởi tạo bản DRAFT nếu chưa có")
    void testGetMyEvaluationCreatesDraftWhenNotExists() {
        when(userRepository.findByPersonalId("CB001")).thenReturn(Optional.of(employee));
        when(periodRepository.findById("period-2026-2027")).thenReturn(Optional.of(period));
        when(evaluationRepository.findByPeriodIdAndUserId("period-2026-2027", "user-uuid-1"))
                .thenReturn(Optional.empty());

        when(evaluationRepository.save(any(PersonalEvaluation.class)))
                .thenAnswer(inv -> {
                    PersonalEvaluation p = inv.getArgument(0);
                    p.setId("eval-uuid-1");
                    return p;
                });

        PersonalEvaluationResponseDto res = evaluationService.getMyEvaluation("period-2026-2027", "CB001");

        assertThat(res).isNotNull();
        assertThat(res.getStatus()).isEqualTo(PersonalEvaluationStatus.DRAFT);
        assertThat(res.getUserId()).isEqualTo("user-uuid-1");
        assertThat(res.getPersonalId()).isEqualTo("CB001");
        verify(evaluationRepository, times(1)).save(any(PersonalEvaluation.class));
    }

    @Test
    @DisplayName("Nộp chính thức thành công trước hạn chót: Chuyển trạng thái sang SUBMITTED")
    void testSubmitEvaluationSuccess() {
        when(userRepository.findByPersonalId("CB001")).thenReturn(Optional.of(employee));
        when(periodRepository.findById("period-2026-2027")).thenReturn(Optional.of(period));
        when(userRepository.findById("user-uuid-1")).thenReturn(Optional.of(employee));

        PersonalEvaluation existing = PersonalEvaluation.builder()
                .id("eval-uuid-1")
                .period(period)
                .userId(employee.getId())
                .status(PersonalEvaluationStatus.DRAFT)
                .build();
        when(evaluationRepository.findByPeriodIdAndUserId("period-2026-2027", "user-uuid-1"))
                .thenReturn(Optional.of(existing));

        when(evaluationRepository.save(any(PersonalEvaluation.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        PersonalEvaluationRequestDto req = PersonalEvaluationRequestDto.builder()
                .periodId("period-2026-2027")
                .formType(EvaluationFormType.MAU_02_VIEN_CHUC)
                .selfRating(AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU)
                .registeredTitles(List.of("TITLE_LDTT_CN", "TITLE_CSTDCS"))
                .strengths("Hoàn thành vượt mức giờ giảng và có 1 đề tài NCKH")
                .weaknesses("Cần công bố thêm bài báo quốc tế")
                .remedies("Tham gia nhóm nghiên cứu mạnh")
                .signatureUrl(SIG)
                .cstdcsReportJson("{\"mau\":\"06\"}")
                .isProxy(false)
                .build();

        givenRatedMonths(12);
        givenEligibility(List.of(), List.of());
        PersonalEvaluationResponseDto res = evaluationService.submitEvaluation(req, "CB001");

        assertThat(res.getStatus()).isEqualTo(PersonalEvaluationStatus.SUBMITTED);
        assertThat(res.getRatedMonths()).isEqualTo(12);
        assertThat(res.getSubmittedAt()).isNotNull();
        assertThat(res.getSelfRating()).isEqualTo(AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU);
    }

    @Test
    @DisplayName("Nộp thất bại khi đã quá hạn chót nộp cá nhân (10/7)")
    void testSubmitEvaluationFailsWhenOverdue() {
        Calendar past = Calendar.getInstance();
        past.add(Calendar.DAY_OF_MONTH, -1); // Đã quá hạn hôm qua
        period.setPersonalDeadline(past.getTime());

        when(userRepository.findByPersonalId("CB001")).thenReturn(Optional.of(employee));
        when(userRepository.findById("user-uuid-1")).thenReturn(Optional.of(employee));
        when(periodRepository.findById("period-2026-2027")).thenReturn(Optional.of(period));

        PersonalEvaluationRequestDto req = PersonalEvaluationRequestDto.builder()
                .periodId("period-2026-2027")
                .formType(EvaluationFormType.MAU_02_VIEN_CHUC)
                .selfRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)
                .build();

        assertThatThrownBy(() -> evaluationService.submitEvaluation(req, "CB001"))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("hết hạn nộp hồ sơ cá nhân");

        verify(evaluationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Nộp hộ (Proxy Input) thất bại khi thiếu bản scan chữ ký xác nhận")
    void testProxySubmitFailsWithoutSignatureScan() {
        when(userRepository.findByPersonalId("CB001")).thenReturn(Optional.of(employee));
        when(periodRepository.findById("period-2026-2027")).thenReturn(Optional.of(period));

        PersonalEvaluationRequestDto req = PersonalEvaluationRequestDto.builder()
                .periodId("period-2026-2027")
                .formType(EvaluationFormType.MAU_02_VIEN_CHUC)
                .selfRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)
                .isProxy(true)
                .proxyTargetUserId("target-uuid-2")
                .proxySignatureScanUrl(null) // Thiếu file scan
                .build();

        assertThatThrownBy(() -> evaluationService.submitEvaluation(req, "CB001"))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("chữ ký xác nhận");

        verify(evaluationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Nhận xét Cấp ủy Chi bộ: Cập nhật nhận xét và chuyển sang PARTY_REVIEWED")
    void testSubmitPartyCellReviewSuccess() {
        User secretary = User.builder()
                .id("sec-uuid")
                .personalId("BT001")
                .fullName("Bí thư Chi bộ")
                .build();
        when(userRepository.findByPersonalId("BT001")).thenReturn(Optional.of(secretary));

        PersonalEvaluation eval = PersonalEvaluation.builder()
                .id("eval-uuid-1")
                .period(period)
                .userId(employee.getId())
                .isManager(true)
                .isPartyMember(true)
                .partyCellId("cell-cntt")
                .status(PersonalEvaluationStatus.SUBMITTED)
                .build();
        when(evaluationRepository.findById("eval-uuid-1")).thenReturn(Optional.of(eval));

        when(partyReviewRepository.findByEvaluation_Id("eval-uuid-1")).thenReturn(Optional.empty());
        when(partyReviewRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        PartyCellReviewRequestDto req = PartyCellReviewRequestDto.builder()
                .evaluationId("eval-uuid-1")
                .politicalMoralAssessment("Gương mẫu, lập trường tư tưởng vững vàng")
                .leadershipAssessment("Hoàn thành tốt nhiệm vụ quản lý bộ môn")
                .politicalIdeology("Tốt").ethicsLifestyle("Tốt").disciplineAwareness("Tốt").workStyle("Tốt")
                .signatureUrl(SIG)
                .build();

        PartyCellReviewResponseDto res = evaluationService.submitPartyCellReview(req, "BT001");

        assertThat(res).isNotNull();
        assertThat(res.getPoliticalIdeology()).isEqualTo("Tốt");
        assertThat(eval.getStatus()).isEqualTo(PersonalEvaluationStatus.PARTY_REVIEWED);
        verify(evaluationRepository, times(1)).save(eval);
    }

    @Test
    @DisplayName("TC-01: chưa đủ 12 tháng xếp loại vẫn được nộp bản tự kiểm điểm (không đăng ký danh hiệu)")
    void testSubmitAllowedWithoutTwelveRatedMonths() {
        givenExistingDraft();
        givenRatedMonths(4);
        givenEligibility(List.of("Mới tuyển dụng, thời gian làm việc dưới 06 tháng"), List.of("Không đạt tiêu chuẩn Lao động tiên tiến"));
        when(evaluationRepository.save(any(PersonalEvaluation.class))).thenAnswer(inv -> inv.getArgument(0));

        PersonalEvaluationResponseDto res = evaluationService.submitEvaluation(
                request(List.of()).selfRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU).build(), "CB001");

        assertThat(res.getStatus()).isEqualTo(PersonalEvaluationStatus.SUBMITTED);
        assertThat(res.getRegisteredTitles()).isEmpty();
    }

    @Test
    @DisplayName("Nộp chính thức đăng ký danh hiệu không đạt chuẩn CV 882 → bị từ chối kèm lý do")
    void testSubmitRejectsIneligibleTitle() {
        givenExistingDraft();
        givenEligibility(List.of(), List.of("Có 1 tháng xếp loại dưới A (CV 882 tr.5)"));

        assertThatThrownBy(() -> evaluationService.submitEvaluation(
                request(List.of("TITLE_LDTT_CN", "TITLE_CSTDCS")).cstdcsReportJson("{}").build(), "CB001"))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Chiến sĩ thi đua cơ sở")
                .hasMessageContaining("dưới A");
        verify(evaluationRepository, never()).save(any(PersonalEvaluation.class));
    }

    @Test
    @DisplayName("TC-10: đăng ký CSTĐCS mà chưa có Báo cáo thành tích mẫu số 6 → không nộp được")
    void testSubmitCstdcsRequiresMau06() {
        givenExistingDraft();
        givenEligibility(List.of(), List.of());

        assertThatThrownBy(() -> evaluationService.submitEvaluation(
                request(List.of("TITLE_LDTT_CN", "TITLE_CSTDCS")).build(), "CB001"))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("mẫu số 6");
        verify(evaluationRepository, never()).save(any(PersonalEvaluation.class));
    }

    @Test
    @DisplayName("Lưu nháp: danh hiệu không đạt bị loại khỏi danh sách đăng ký, không báo lỗi")
    void testSaveDraftDropsIneligibleTitle() {
        givenExistingDraft();
        givenEligibility(List.of(), List.of("Chưa \"Hoàn thành xuất sắc nhiệm vụ\" và chưa có sáng kiến"));
        when(evaluationRepository.save(any(PersonalEvaluation.class))).thenAnswer(inv -> inv.getArgument(0));

        PersonalEvaluationResponseDto res = evaluationService.saveDraft(
                request(List.of("TITLE_LDTT_CN", "TITLE_CSTDCS")).build(), "CB001");

        assertThat(res.getRegisteredTitles()).containsExactly("TITLE_LDTT_CN");
    }

    @Test
    @DisplayName("TC-04: Hoàn thành tốt + có sáng kiến (engine ELIGIBLE) → được đăng ký CSTĐCS")
    void testGoodRatingWithInnovationCanRegisterCstdcs() {
        givenExistingDraft();
        givenEligibility(List.of(), List.of());
        when(evaluationRepository.save(any(PersonalEvaluation.class))).thenAnswer(inv -> inv.getArgument(0));

        PersonalEvaluationResponseDto res = evaluationService.submitEvaluation(
                request(List.of("TITLE_LDTT_CN", "TITLE_CSTDCS"))
                        .selfRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)
                        .cstdcsReportJson("{\"mau\":\"06\"}").build(), "CB001");

        assertThat(res.getRegisteredTitles()).containsExactly("TITLE_LDTT_CN", "TITLE_CSTDCS");
    }

    // ---- Nộp hộ: quyền theo đơn vị + bản scan phải là object key do hệ thống cấp ----

    private static final String VALID_KEY = "evaluations/period-2026-2027/proxy-signatures/123e4567-e89b-12d3-a456-426614174000_scan.pdf";

    private User secretaryOf(Department dept) {
        User s = User.builder().id("sec-uuid").personalId("TK001").fullName("Thư ký").department(dept).build();
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.TestingAuthenticationToken("TK001", "x", "ROLE_THU_KY"));
        when(userRepository.findByPersonalId("TK001")).thenReturn(Optional.of(s));
        return s;
    }

    private PersonalEvaluationRequestDto proxyDraft(String scan) {
        return request(List.of()).isProxy(true).proxyTargetUserId("user-uuid-1").proxySignatureScanUrl(scan).build();
    }

    @org.junit.jupiter.api.AfterEach
    void clearSecurity() {
        org.springframework.security.core.context.SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("Bảo mật: cán bộ không có vai trò quản lý không được lưu hồ sơ thay người khác")
    void proxyDraftByPlainStaffIsRejected() {
        User other = User.builder().id("u-other").personalId("CB999").department(department).build();
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.TestingAuthenticationToken("CB999", "x", "ROLE_GIANG_VIEN"));
        when(userRepository.findByPersonalId("CB999")).thenReturn(Optional.of(other));
        when(periodRepository.findById("period-2026-2027")).thenReturn(Optional.of(period));
        when(userRepository.findById("user-uuid-1")).thenReturn(Optional.of(employee));

        assertThatThrownBy(() -> evaluationService.saveDraft(proxyDraft(VALID_KEY), "CB999"))
                .isInstanceOf(AppException.class).hasMessageContaining("Không có quyền nộp hộ");
        verify(evaluationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Thư ký khoa khác không được nộp hộ")
    void proxyByOtherUnitSecretaryIsRejected() {
        secretaryOf(Department.builder().id("dept-kt").build());
        when(periodRepository.findById("period-2026-2027")).thenReturn(Optional.of(period));
        when(userRepository.findById("user-uuid-1")).thenReturn(Optional.of(employee));

        assertThatThrownBy(() -> evaluationService.saveDraft(proxyDraft(VALID_KEY), "TK001"))
                .isInstanceOf(AppException.class);
        verify(evaluationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Thư ký cùng khoa lưu nháp nộp hộ với bản scan đã tải lên → lưu object key")
    void proxyBySameUnitSecretaryStoresKey() {
        User sec = secretaryOf(department);
        givenExistingDraft();
        givenEligibility(List.of(), List.of());
        when(evaluationRepository.save(any(PersonalEvaluation.class))).thenAnswer(inv -> inv.getArgument(0));

        PersonalEvaluationResponseDto res = evaluationService.saveDraft(proxyDraft(VALID_KEY), "TK001");
        assertThat(res.getProxySignatureScanUrl()).isEqualTo(VALID_KEY);
        assertThat(res.getProxyUserId()).isEqualTo(sec.getId());
    }

    @Test
    @DisplayName("Bản scan nhập dạng URL tự do bị từ chối (phải tải lên qua hệ thống)")
    void proxyScanUrlIsRejected() {
        secretaryOf(department);
        givenExistingDraft();
        givenEligibility(List.of(), List.of());

        assertThatThrownBy(() -> evaluationService.saveDraft(proxyDraft("https://storage.iuh.edu.vn/x.pdf"), "TK001"))
                .isInstanceOf(AppException.class).hasMessageContaining("tải lên qua hệ thống");
        verify(evaluationRepository, never()).save(any());
    }

    @Test
    @DisplayName("Tải bản scan: người không liên quan bị chặn; người nộp hộ được tải")
    void proxySignatureDownloadPermission() {
        PersonalEvaluation eval = PersonalEvaluation.builder().id("eval-uuid-1").userId("user-uuid-1")
                .isProxy(true).proxyUserId("sec-uuid").proxySignatureScanUrl(VALID_KEY).build();
        when(evaluationRepository.findById("eval-uuid-1")).thenReturn(Optional.of(eval));

        User stranger = User.builder().id("u-x").personalId("CB777").build();
        org.springframework.security.core.context.SecurityContextHolder.getContext().setAuthentication(
                new org.springframework.security.authentication.TestingAuthenticationToken("CB777", "x", "ROLE_GIANG_VIEN"));
        when(userRepository.findByPersonalId("CB777")).thenReturn(Optional.of(stranger));
        assertThatThrownBy(() -> evaluationService.getProxySignatureKey("eval-uuid-1", "CB777")).isInstanceOf(AppException.class);

        secretaryOf(department);
        assertThat(evaluationService.getProxySignatureKey("eval-uuid-1", "TK001")).isEqualTo(VALID_KEY);
    }
}
