package fit.iuh.evaluation.service;

import fit.iuh.evaluation.engine.dto.EligibilityResult;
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
                .thenReturn(List.of());
        when(disciplineRecordRepository.findActiveDisciplinesInPeriod(anyString(), any(LocalDate.class), any(LocalDate.class)))
                .thenReturn(List.of());
        when(innovationQueryService.hasApprovedInnovation("USR_001", "2026-2027")).thenReturn(false);

        EligibilityResult result = eligibilityService.evaluatePersonalLdtt("USR_001", "PERIOD_2026_2027");

        assertTrue(result.eligible());
        assertEquals(AwardTitle.TITLE_LDTT_CN, result.awardTitle());
        assertTrue(result.failedReasons().isEmpty());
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

        assertFalse(result.eligible());
        assertTrue(result.failedReasons().stream().anyMatch(r -> r.contains("bị kỷ luật")));
    }
}
