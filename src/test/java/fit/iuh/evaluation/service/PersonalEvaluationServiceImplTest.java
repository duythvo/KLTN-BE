package fit.iuh.evaluation.service;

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
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Kiểm thử Nghiệp vụ Đánh giá Cá nhân (PersonalEvaluationService - Module 1)")
class PersonalEvaluationServiceImplTest {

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

    private void givenRatedMonths(int count) {
        List<fit.iuh.evaluation.entity.MonthlyRating> ratings = new java.util.ArrayList<>();
        for (int m = 1; m <= count; m++)
            ratings.add(fit.iuh.evaluation.entity.MonthlyRating.builder().userId("user-uuid-1").month(m).year(2026).build());
        org.mockito.Mockito.lenient().when(monthlyRatingRepository.findByUserIdAndPeriodIdOrderByMonthAsc("user-uuid-1", "period-2026-2027"))
                .thenReturn(ratings);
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
                .isProxy(false)
                .build();

        givenRatedMonths(12);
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
        when(periodRepository.findById("period-2026-2027")).thenReturn(Optional.of(period));

        PersonalEvaluationRequestDto req = PersonalEvaluationRequestDto.builder()
                .periodId("period-2026-2027")
                .formType(EvaluationFormType.MAU_02_VIEN_CHUC)
                .selfRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)
                .build();

        assertThatThrownBy(() -> evaluationService.submitEvaluation(req, "CB001"))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("quá hạn chót");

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
                .suggestedRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)
                .build();

        PartyCellReviewResponseDto res = evaluationService.submitPartyCellReview(req, "BT001");

        assertThat(res).isNotNull();
        assertThat(res.getSuggestedRating()).isEqualTo(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU);
        assertThat(eval.getStatus()).isEqualTo(PersonalEvaluationStatus.PARTY_REVIEWED);
        verify(evaluationRepository, times(1)).save(eval);
    }

    @Test
    @DisplayName("Chưa đủ 12 tháng xếp loại: không được nộp hồ sơ")
    void testSubmitBlockedWithoutTwelveRatedMonths() {
        when(userRepository.findByPersonalId("CB001")).thenReturn(Optional.of(employee));
        when(periodRepository.findById("period-2026-2027")).thenReturn(Optional.of(period));
        when(userRepository.findById("user-uuid-1")).thenReturn(Optional.of(employee));
        givenRatedMonths(11);
        PersonalEvaluationRequestDto req = PersonalEvaluationRequestDto.builder()
                .periodId("period-2026-2027").formType(EvaluationFormType.MAU_02_VIEN_CHUC)
                .selfRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU).isProxy(false).build();

        assertThatThrownBy(() -> evaluationService.submitEvaluation(req, "CB001"))
                .isInstanceOf(fit.iuh.shared.exception.AppException.class)
                .hasMessageContaining("11/12");
        verify(evaluationRepository, org.mockito.Mockito.never()).save(any(PersonalEvaluation.class));
    }
}
