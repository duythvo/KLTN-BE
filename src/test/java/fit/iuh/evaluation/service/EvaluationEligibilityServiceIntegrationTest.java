package fit.iuh.evaluation.service;

import fit.iuh.evaluation.dto.MonthlyRatingItemDto;
import fit.iuh.evaluation.dto.PersonalEligibilitySummaryDto;
import fit.iuh.evaluation.engine.dto.EligibilityResult;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.engine.enums.EligibilityStatus;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.engine.enums.AwardTitle;
import fit.iuh.evaluation.engine.enums.DisciplineSeverity;
import fit.iuh.evaluation.engine.enums.MonthlyRatingGrade;
import fit.iuh.evaluation.entity.DisciplineRecord;
import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.entity.MonthlyRating;
import fit.iuh.evaluation.entity.enums.PeriodStatus;
import fit.iuh.evaluation.repository.DisciplineRecordRepository;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.evaluation.repository.MonthlyRatingRepository;
import fit.iuh.evaluation.service.impl.EvaluationEligibilityServiceImpl;
import fit.iuh.evaluation.service.impl.EvaluationPeriodServiceImpl;
import fit.iuh.evaluation.service.impl.RuleSetServiceImpl;
import fit.iuh.innovation.service.innovation.InnovationQueryService;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Kiểm thử Tích hợp Dịch vụ Đánh giá Thi đua (EvaluationEligibilityService)")
class EvaluationEligibilityServiceIntegrationTest {

    @Mock
    UserRepository userRepository;

    @Mock
    EvaluationPeriodService periodService;

    @Mock
    RuleSetService ruleSetService;

    @Mock
    MonthlyRatingRepository monthlyRatingRepository;

    @Mock
    DisciplineRecordRepository disciplineRecordRepository;

    @Mock
    InnovationQueryService innovationQueryService;

    @Mock
    fit.iuh.evaluation.repository.PersonalEvaluationRepository personalEvaluationRepository;

    @InjectMocks
    EvaluationEligibilityServiceImpl eligibilityService;

    private User testUser;
    private EvaluationPeriod testPeriod;

    @BeforeEach
    void setUp() {
        testUser = User.builder()
                .id("USR_001")
                .personalId("GV_2026")
                .fullName("TS. Nguyễn Văn A")
                .roles(Set.of())
                .build();

        Calendar cal = Calendar.getInstance();
        cal.set(2026, Calendar.SEPTEMBER, 1);
        Date startDate = cal.getTime();
        cal.set(2027, Calendar.JULY, 31);
        Date endDate = cal.getTime();

        testPeriod = EvaluationPeriod.builder()
                .id("PERIOD_2026_2027")
                .academicYear("2026-2027")
                .name("Kỳ đánh giá năm học 2026-2027")
                .startDate(startDate)
                .endDate(endDate)
                .personalDeadline(endDate)
                .unitDeadline(endDate)
                .status(PeriodStatus.OPEN)
                .build();
    }

    private PersonalEvaluation submittedWith(AnnualEvaluationRating rating) {
        return PersonalEvaluation.builder().userId("USR_001").period(testPeriod).selfRating(rating).build();
    }

    private void givenRatings(Map<Integer, MonthlyRatingGrade> byMonth) {
        List<MonthlyRating> ratings = new ArrayList<>();
        byMonth.forEach((m, g) -> ratings.add(MonthlyRating.builder().userId("USR_001").month(m).year(2026).rating(g).build()));
        when(monthlyRatingRepository.findByUserIdInAndPeriodIdOrderByMonthAsc(anyCollection(), anyString())).thenReturn(ratings);
    }

    @Test
    @DisplayName("Thành công: Cán bộ đạt LĐTT khi có 11 tháng A, 1 tháng B, không kỷ luật")
    void evaluatePersonalLdtt_eligible() {
        when(userRepository.findById("USR_001")).thenReturn(Optional.of(testUser));
        when(periodService.getPeriodById("PERIOD_2026_2027")).thenReturn(testPeriod);

        List<MonthlyRating> ratings = new ArrayList<>();
        for (int m = 1; m <= 11; m++) {
            ratings.add(MonthlyRating.builder().userId("USR_001").month(m).year(2026).rating(MonthlyRatingGrade.A).build());
        }
        ratings.add(MonthlyRating.builder().userId("USR_001").month(12).year(2026).rating(MonthlyRatingGrade.B).build());

        when(monthlyRatingRepository.findByUserIdInAndPeriodIdOrderByMonthAsc(anyCollection(), anyString()))
                .thenReturn(ratings);
        when(personalEvaluationRepository.findByPeriodIdAndUserIdIn(anyString(), anyList()))
                .thenReturn(List.of(submittedWith(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)));
        when(disciplineRecordRepository.findActiveDisciplinesInPeriod(anyString(), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of());
        when(innovationQueryService.hasApprovedInnovation("USR_001", "2026-2027")).thenReturn(false);

        EligibilityResult result = eligibilityService.evaluatePersonalLdtt("USR_001", "PERIOD_2026_2027");

        assertTrue(result.eligible());
        assertEquals(AwardTitle.TITLE_LDTT_CN, result.awardTitle());
        assertTrue(result.failedReasons().isEmpty());
    }

    @Test
    @DisplayName("TC-02: 7 tháng A + 5 tháng thai sản → không bị trừ thời gian công tác, LĐTT ELIGIBLE")
    void maternityIsNotSubtracted() {
        when(userRepository.findById("USR_001")).thenReturn(Optional.of(testUser));
        when(periodService.getPeriodById("PERIOD_2026_2027")).thenReturn(testPeriod);
        Map<Integer, MonthlyRatingGrade> byMonth = new LinkedHashMap<>();
        for (int m : List.of(8, 9, 10, 11, 12, 1, 2)) byMonth.put(m, MonthlyRatingGrade.A);
        for (int m : List.of(3, 4, 5, 6, 7)) byMonth.put(m, MonthlyRatingGrade.NGHI_THAI_SAN);
        givenRatings(byMonth);
        when(personalEvaluationRepository.findByPeriodIdAndUserIdIn(anyString(), anyList()))
                .thenReturn(List.of(submittedWith(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)));
        when(disciplineRecordRepository.findActiveDisciplinesInPeriod(anyString(), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of());
        when(innovationQueryService.hasApprovedInnovation(anyString(), anyString())).thenReturn(false);

        PersonalEligibilitySummaryDto summary = eligibilityService.evaluatePersonalEligibility("USR_001", "PERIOD_2026_2027");

        assertEquals(12, summary.getSnapshot().workingMonths());
        assertEquals(0, summary.getSnapshot().missingMonths());
        assertEquals(EligibilityStatus.ELIGIBLE, summary.getLdttResult().status());
    }

    @Test
    @DisplayName("TC-07: tháng 7 chưa ban hành, 11 tháng A, mức Xuất sắc (override từ form) → LĐTT ELIGIBLE, CSTĐCS PENDING_DATA; lưới 12 ô T8→T7")
    void julyMissingWithRatingOverride() {
        when(userRepository.findById("USR_001")).thenReturn(Optional.of(testUser));
        when(periodService.getPeriodById("PERIOD_2026_2027")).thenReturn(testPeriod);
        Map<Integer, MonthlyRatingGrade> byMonth = new LinkedHashMap<>();
        for (int m : List.of(8, 9, 10, 11, 12, 1, 2, 3, 4, 5, 6)) byMonth.put(m, MonthlyRatingGrade.A);
        givenRatings(byMonth);
        when(personalEvaluationRepository.findByPeriodIdAndUserIdIn(anyString(), anyList()))
                .thenReturn(List.of(submittedWith(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)));
        when(disciplineRecordRepository.findActiveDisciplinesInPeriod(anyString(), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of());
        when(innovationQueryService.hasApprovedInnovation(anyString(), anyString())).thenReturn(false);

        PersonalEligibilitySummaryDto summary = eligibilityService.evaluatePersonalEligibility(
                "USR_001", "PERIOD_2026_2027", AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU);

        assertEquals(1, summary.getSnapshot().missingMonths());
        assertEquals(EligibilityStatus.ELIGIBLE, summary.getLdttResult().status());
        assertEquals(EligibilityStatus.PENDING_DATA, summary.getCstdcsResult().status());

        List<MonthlyRatingItemDto> grid = summary.getMonthlyRatings();
        assertEquals(12, grid.size());
        assertEquals(8, grid.get(0).getMonth());
        assertEquals(2026, grid.get(0).getYear());
        assertEquals(7, grid.get(11).getMonth());
        assertEquals(2027, grid.get(11).getYear());
        assertNull(grid.get(11).getGrade());
    }

    @Test
    @DisplayName("TC-01: tuyển dụng 15/02/2027 → newHire, 6 tháng làm việc (T2→T7), các tháng trước tuyển dụng không bị tính thiếu")
    void newHireWorkingMonths() {
        testUser.setHireDate(LocalDate.of(2027, 2, 15));
        when(userRepository.findById("USR_001")).thenReturn(Optional.of(testUser));
        when(periodService.getPeriodById("PERIOD_2026_2027")).thenReturn(testPeriod);
        Map<Integer, MonthlyRatingGrade> byMonth = new LinkedHashMap<>();
        for (int m : List.of(2, 3, 4, 5, 6, 7)) byMonth.put(m, MonthlyRatingGrade.A);
        givenRatings(byMonth);
        when(personalEvaluationRepository.findByPeriodIdAndUserIdIn(anyString(), anyList()))
                .thenReturn(List.of(submittedWith(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)));
        when(disciplineRecordRepository.findActiveDisciplinesInPeriod(anyString(), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of());
        when(innovationQueryService.hasApprovedInnovation(anyString(), anyString())).thenReturn(false);

        PersonalEligibilitySummaryDto summary = eligibilityService.evaluatePersonalEligibility("USR_001", "PERIOD_2026_2027");

        assertTrue(summary.getSnapshot().newHire());
        assertEquals(6, summary.getSnapshot().workingMonths());
        assertEquals(0, summary.getSnapshot().missingMonths());
        assertFalse(summary.getMonthlyRatings().get(0).getEmployed());
        // D-1: đủ 6 tháng nên không bị loại vì "dưới 06 tháng", nhưng không đủ 11 tháng A
        assertEquals(EligibilityStatus.INELIGIBLE, summary.getLdttResult().status());
        assertTrue(summary.getLdttResult().failedReasons().stream().anyMatch(r -> r.contains("đạt 6/11")));
        assertTrue(summary.getLdttResult().failedReasons().stream().noneMatch(r -> r.contains("dưới 06 tháng")));
    }

    @Test
    @DisplayName("Điểm của tháng trước ngày tuyển dụng (tệp nạp có) vẫn hiện trên lưới nhưng KHÔNG được engine tính")
    void ratingsBeforeHireAreIgnored() {
        testUser.setHireDate(LocalDate.of(2027, 2, 15));
        when(userRepository.findById("USR_001")).thenReturn(Optional.of(testUser));
        when(periodService.getPeriodById("PERIOD_2026_2027")).thenReturn(testPeriod);
        // Tệp nạp lỡ có điểm A cho cả 12 tháng, kể cả T8–T1 trước khi tuyển dụng
        Map<Integer, MonthlyRatingGrade> byMonth = new LinkedHashMap<>();
        for (int m : List.of(8, 9, 10, 11, 12, 1, 2, 3, 4, 5, 6, 7)) byMonth.put(m, MonthlyRatingGrade.A);
        givenRatings(byMonth);
        when(personalEvaluationRepository.findByPeriodIdAndUserIdIn(anyString(), anyList()))
                .thenReturn(List.of(submittedWith(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)));
        when(disciplineRecordRepository.findActiveDisciplinesInPeriod(anyString(), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of());
        when(innovationQueryService.hasApprovedInnovation(anyString(), anyString())).thenReturn(false);

        PersonalEligibilitySummaryDto summary = eligibilityService.evaluatePersonalEligibility("USR_001", "PERIOD_2026_2027");

        assertEquals(6, summary.getSnapshot().monthlyRatings().size()); // chỉ T2 → T7
        assertEquals(MonthlyRatingGrade.A, summary.getMonthlyRatings().get(0).getGrade()); // T8 vẫn hiện trên lưới
        assertFalse(summary.getMonthlyRatings().get(0).getEmployed());
        assertEquals(EligibilityStatus.INELIGIBLE, summary.getLdttResult().status()); // không đủ 11 tháng A
    }

    @Test
    @DisplayName("Bị loại LĐTT: Cán bộ bị kỷ luật Khiển trách theo ma trận Worst-case Wins")
    void evaluatePersonalLdtt_disqualifiedByDiscipline() {
        when(userRepository.findById("USR_001")).thenReturn(Optional.of(testUser));
        when(periodService.getPeriodById("PERIOD_2026_2027")).thenReturn(testPeriod);

        List<MonthlyRating> ratings = new ArrayList<>();
        for (int m = 1; m <= 12; m++) {
            ratings.add(MonthlyRating.builder().userId("USR_001").month(m).year(2026).rating(MonthlyRatingGrade.A).build());
        }
        when(monthlyRatingRepository.findByUserIdInAndPeriodIdOrderByMonthAsc(anyCollection(), anyString()))
                .thenReturn(ratings);
        when(personalEvaluationRepository.findByPeriodIdAndUserIdIn(anyString(), anyList()))
                .thenReturn(List.of());

        DisciplineRecord reprimand = DisciplineRecord.builder()
                .userId("USR_001")
                .decisionNumber("QD-123/KL")
                .disciplineLevel(DisciplineSeverity.REPRIMAND)
                .effectiveFrom(LocalDate.of(2026, 10, 1))
                .reason("Vi phạm quy chế chuyên môn")
                .build();

        when(disciplineRecordRepository.findActiveDisciplinesInPeriod(anyString(), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of(reprimand));

        EligibilityResult result = eligibilityService.evaluatePersonalLdtt("USR_001", "PERIOD_2026_2027");

        assertEquals(EligibilityStatus.INELIGIBLE, result.status());
        assertTrue(result.failedReasons().stream().anyMatch(r -> r.contains("kỷ luật từ hình thức khiển trách")));
    }
}
