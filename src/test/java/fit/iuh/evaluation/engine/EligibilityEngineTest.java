package fit.iuh.evaluation.engine;

import fit.iuh.evaluation.engine.dto.EligibilityResult;
import fit.iuh.evaluation.engine.dto.PersonalEvaluationSnapshot;
import fit.iuh.evaluation.engine.dto.RuleSetConfigSnapshot;
import fit.iuh.evaluation.engine.dto.UnitEvaluationSnapshot;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.engine.enums.AwardTitle;
import fit.iuh.evaluation.engine.enums.DisciplineSeverity;
import fit.iuh.evaluation.engine.enums.MonthlyRatingGrade;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Kiểm thử Động cơ Thẩm định Quy tắc Thi đua (Eligibility Engine)")
class EligibilityEngineTest {

    private final RuleSetConfigSnapshot defaultRules = RuleSetConfigSnapshot.defaultCv882();

    private List<MonthlyRatingGrade> createMonths(int countA, int countB, int countC, int countD) {
        List<MonthlyRatingGrade> list = new ArrayList<>();
        for (int i = 0; i < countA; i++) list.add(MonthlyRatingGrade.A);
        for (int i = 0; i < countB; i++) list.add(MonthlyRatingGrade.B);
        for (int i = 0; i < countC; i++) list.add(MonthlyRatingGrade.C);
        for (int i = 0; i < countD; i++) list.add(MonthlyRatingGrade.D);
        return list;
    }

    @Nested
    @DisplayName("1. Thẩm định Lao động tiên tiến cá nhân (TITLE_LDTT_CN)")
    class PersonalLdttTests {

        @Test
        @DisplayName("Hợp lệ: 12 tháng A, HTXSNV, không kỷ luật")
        void valid_standardFullA() {
            PersonalEvaluationSnapshot snapshot = PersonalEvaluationSnapshot.builder()
                    .staffId("NV01")
                    .fullName("Nguyễn Văn A")
                    .annualRating(AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU)
                    .monthlyRatings(createMonths(12, 0, 0, 0))
                    .maxDisciplineSeverity(DisciplineSeverity.NONE)
                    .build();

            EligibilityResult result = EligibilityEngine.evaluatePersonalLdtt(snapshot, defaultRules);

            assertTrue(result.eligible());
            assertEquals(AwardTitle.TITLE_LDTT_CN, result.awardTitle());
            assertTrue(result.failedReasons().isEmpty());
        }

        @Test
        @DisplayName("Hợp lệ: 11 tháng A, 1 tháng B, HTTNV, chuyên viên")
        void valid_minimumElevenA() {
            PersonalEvaluationSnapshot snapshot = PersonalEvaluationSnapshot.builder()
                    .staffId("NV02")
                    .annualRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)
                    .monthlyRatings(createMonths(11, 1, 0, 0))
                    .maxDisciplineSeverity(DisciplineSeverity.NONE)
                    .workingMonths(12)
                    .build();

            EligibilityResult result = EligibilityEngine.evaluatePersonalLdtt(snapshot, defaultRules);

            assertTrue(result.eligible());
        }

        @Test
        @DisplayName("Loại bỏ: Chỉ có 10 tháng A (thiếu 1 tháng A theo chuẩn 11A)")
        void invalid_tenMonthsA() {
            PersonalEvaluationSnapshot snapshot = PersonalEvaluationSnapshot.builder()
                    .staffId("NV03")
                    .annualRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)
                    .monthlyRatings(createMonths(10, 2, 0, 0))
                    .maxDisciplineSeverity(DisciplineSeverity.NONE)
                    .workingMonths(12)
                    .build();

            EligibilityResult result = EligibilityEngine.evaluatePersonalLdtt(snapshot, defaultRules);

            assertFalse(result.eligible());
            assertTrue(result.failedReasons().stream().anyMatch(r -> r.contains("Không đủ số tháng xếp loại A")));
        }

        @Test
        @DisplayName("Loại bỏ: Làm việc dưới 6 tháng trong năm học")
        void invalid_underSixMonths() {
            PersonalEvaluationSnapshot snapshot = PersonalEvaluationSnapshot.builder()
                    .staffId("NV_NEW_01")
                    .annualRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)
                    .monthlyRatings(createMonths(5, 0, 0, 0))
                    .maxDisciplineSeverity(DisciplineSeverity.NONE)
                    .workingMonths(5)
                    .build();

            EligibilityResult result = EligibilityEngine.evaluatePersonalLdtt(snapshot, defaultRules);

            assertFalse(result.eligible());
            assertTrue(result.failedReasons().stream().anyMatch(r -> r.contains("dưới 6 tháng")));
        }

        @Test
        @DisplayName("Loại bỏ: Làm việc từ 6 đến dưới 11 tháng (không đủ 11 tháng công tác)")
        void invalid_underElevenMonths() {
            PersonalEvaluationSnapshot snapshot = PersonalEvaluationSnapshot.builder()
                    .staffId("NV_NEW_02")
                    .annualRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)
                    .monthlyRatings(createMonths(9, 0, 0, 0))
                    .maxDisciplineSeverity(DisciplineSeverity.NONE)
                    .workingMonths(9)
                    .build();

            EligibilityResult result = EligibilityEngine.evaluatePersonalLdtt(snapshot, defaultRules);

            assertFalse(result.eligible());
            assertTrue(result.failedReasons().stream().anyMatch(r -> r.contains("chưa đủ 11 tháng")));
        }

        @Test
        @DisplayName("Loại bỏ: Có 1 tháng xếp loại C dù đủ 11 tháng A")
        void invalid_hasMonthC() {
            PersonalEvaluationSnapshot snapshot = PersonalEvaluationSnapshot.builder()
                    .staffId("NV04")
                    .annualRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)
                    .monthlyRatings(createMonths(11, 0, 1, 0))
                    .maxDisciplineSeverity(DisciplineSeverity.NONE)
                    .build();

            EligibilityResult result = EligibilityEngine.evaluatePersonalLdtt(snapshot, defaultRules);

            assertFalse(result.eligible());
            assertTrue(result.failedReasons().stream().anyMatch(r -> r.contains("xếp loại C hoặc D")));
        }

        @Test
        @DisplayName("Loại bỏ: Bị kỷ luật Khiển trách")
        void invalid_reprimandDiscipline() {
            PersonalEvaluationSnapshot snapshot = PersonalEvaluationSnapshot.builder()
                    .staffId("NV05")
                    .annualRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)
                    .monthlyRatings(createMonths(12, 0, 0, 0))
                    .maxDisciplineSeverity(DisciplineSeverity.REPRIMAND)
                    .build();

            EligibilityResult result = EligibilityEngine.evaluatePersonalLdtt(snapshot, defaultRules);

            assertFalse(result.eligible());
            assertTrue(result.failedReasons().stream().anyMatch(r -> r.contains("bị kỷ luật")));
        }

        @Test
        @DisplayName("Loại bỏ: Giảng viên chưa hoàn thành giờ NCKH")
        void invalid_facultyMissingNckh() {
            PersonalEvaluationSnapshot snapshot = PersonalEvaluationSnapshot.builder()
                    .staffId("GV01")
                    .isFacultyMember(true)
                    .teachingQuotaMet(true)
                    .nckhQuotaMet(false)
                    .annualRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)
                    .monthlyRatings(createMonths(12, 0, 0, 0))
                    .build();

            EligibilityResult result = EligibilityEngine.evaluatePersonalLdtt(snapshot, defaultRules);

            assertFalse(result.eligible());
            assertTrue(result.failedReasons().stream().anyMatch(r -> r.contains("nghiên cứu khoa học")));
        }
    }

    @Nested
    @DisplayName("2. Thẩm định Chiến sĩ thi đua cơ sở (TITLE_CSTDCS)")
    class PersonalCstdcsTests {

        @Test
        @DisplayName("Hợp lệ: Đạt LĐTT + HTXSNV + Có sáng kiến công nhận")
        void valid_cstdcsFullCriteria() {
            PersonalEvaluationSnapshot snapshot = PersonalEvaluationSnapshot.builder()
                    .staffId("GV02")
                    .annualRating(AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU)
                    .monthlyRatings(createMonths(12, 0, 0, 0))
                    .hasApprovedInnovation(true)
                    .build();

            EligibilityResult result = EligibilityEngine.evaluatePersonalCstdcs(snapshot, defaultRules);

            assertTrue(result.eligible());
            assertEquals(AwardTitle.TITLE_CSTDCS, result.awardTitle());
        }

        @Test
        @DisplayName("Loại bỏ: Có sáng kiến nhưng chỉ Hoàn thành tốt nhiệm vụ — Điều 23 Luật TĐKT 2022 yêu cầu Hoàn thành xuất sắc")
        void invalid_cstdcsHttnvEvenWithInnovation() {
            PersonalEvaluationSnapshot snapshot = PersonalEvaluationSnapshot.builder()
                    .staffId("GV03")
                    .annualRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)
                    .monthlyRatings(createMonths(12, 0, 0, 0))
                    .hasApprovedInnovation(true)
                    .build();

            EligibilityResult result = EligibilityEngine.evaluatePersonalCstdcs(snapshot, defaultRules);

            assertFalse(result.eligible());
            assertTrue(result.failedReasons().stream().anyMatch(r -> r.contains("Hoàn thành xuất sắc")));
        }

        @Test
        @DisplayName("Loại bỏ: Chỉ xếp loại Hoàn thành tốt và KHÔNG có sáng kiến/NCKH được công nhận")
        void invalid_cstdcsNoInnovationAndNotExcellent() {
            PersonalEvaluationSnapshot snapshot = PersonalEvaluationSnapshot.builder()
                    .staffId("GV04")
                    .annualRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)
                    .monthlyRatings(createMonths(12, 0, 0, 0))
                    .hasApprovedInnovation(false)
                    .build();

            EligibilityResult result = EligibilityEngine.evaluatePersonalCstdcs(snapshot, defaultRules);

            assertFalse(result.eligible());
            assertTrue(result.failedReasons().stream().anyMatch(r -> r.contains("sáng kiến kinh nghiệm")));
        }
    }

    @Nested
    @DisplayName("3. Tính toán Trần 15% CSTĐCS đơn vị (Integer Math)")
    class UnitCeilingCalculationTests {

        @Test
        @DisplayName("Dưới 7 LĐTT: Trần = 0")
        void underSevenLdtt_ceilingZero() {
            assertEquals(0, EligibilityEngine.calculateUnitCstdcsCeiling(0, defaultRules));
            assertEquals(0, EligibilityEngine.calculateUnitCstdcsCeiling(5, defaultRules));
            assertEquals(0, EligibilityEngine.calculateUnitCstdcsCeiling(6, defaultRules));
        }

        @Test
        @DisplayName("Từ 7 đến 13 LĐTT: Trần = 1")
        void sevenToThirteen_ceilingOne() {
            assertEquals(1, EligibilityEngine.calculateUnitCstdcsCeiling(7, defaultRules));
            assertEquals(1, EligibilityEngine.calculateUnitCstdcsCeiling(10, defaultRules));
            assertEquals(1, EligibilityEngine.calculateUnitCstdcsCeiling(13, defaultRules));
        }

        @Test
        @DisplayName("14 đến 19 LĐTT: Trần = 2")
        void fourteenToNineteen_ceilingTwo() {
            assertEquals(2, EligibilityEngine.calculateUnitCstdcsCeiling(14, defaultRules));
            assertEquals(2, EligibilityEngine.calculateUnitCstdcsCeiling(19, defaultRules));
        }

        @Test
        @DisplayName("20 LĐTT: Trần = 3; 100 LĐTT: Trần = 15")
        void largerScale_floorRounding() {
            assertEquals(3, EligibilityEngine.calculateUnitCstdcsCeiling(20, defaultRules));
            assertEquals(15, EligibilityEngine.calculateUnitCstdcsCeiling(100, defaultRules));
        }
    }

    @Nested
    @DisplayName("4. Thẩm định Tập thể Lao động tiên tiến & Xuất sắc")
    class CollectiveEvaluationTests {

        @Test
        @DisplayName("Tập thể LĐTT: Hợp lệ 10/10 HTNV, 8/10 LĐTT (80%), không kỷ luật")
        void valid_collectiveLdtt() {
            UnitEvaluationSnapshot snapshot = UnitEvaluationSnapshot.builder()
                    .unitId("K_CNTT")
                    .unitName("Khoa CNTT")
                    .totalStaffCount(10)
                    .completedTaskStaffCount(10)
                    .ldttStaffCount(8)
                    .cstdcsStaffCount(1)
                    .maxStaffDisciplineSeverity(DisciplineSeverity.NONE)
                    .build();

            EligibilityResult result = EligibilityEngine.evaluateUnitLdtt(snapshot, defaultRules);

            assertTrue(result.eligible());
            assertEquals(AwardTitle.TITLE_LDTT_TT, result.awardTitle());
        }

        @Test
        @DisplayName("Tập thể LĐTT: Loại bỏ do có 1 người không hoàn thành nhiệm vụ")
        void invalid_collectiveLdtt_missingCompletedTask() {
            UnitEvaluationSnapshot snapshot = UnitEvaluationSnapshot.builder()
                    .unitId("K_CNTT")
                    .totalStaffCount(10)
                    .completedTaskStaffCount(9) // 1 người không hoàn thành
                    .ldttStaffCount(8)
                    .build();

            EligibilityResult result = EligibilityEngine.evaluateUnitLdtt(snapshot, defaultRules);

            assertFalse(result.eligible());
            assertTrue(result.failedReasons().stream().anyMatch(r -> r.contains("không hoàn thành nhiệm vụ")));
        }

        @Test
        @DisplayName("Tập thể LĐTT: Loại bỏ do tỷ lệ LĐTT chỉ đạt 60% (< 70%)")
        void invalid_collectiveLdtt_lowLdttPercentage() {
            UnitEvaluationSnapshot snapshot = UnitEvaluationSnapshot.builder()
                    .unitId("K_CNTT")
                    .totalStaffCount(10)
                    .completedTaskStaffCount(10)
                    .ldttStaffCount(6) // 60% < 70%
                    .build();

            EligibilityResult result = EligibilityEngine.evaluateUnitLdtt(snapshot, defaultRules);

            assertFalse(result.eligible());
            assertTrue(result.failedReasons().stream().anyMatch(r -> r.contains("Tỷ lệ Lao động tiên tiến không đạt")));
        }

        @Test
        @DisplayName("Tập thể LĐTT: Vẫn hợp lệ nếu có cá nhân bị Khiển trách (< Cảnh cáo)")
        void valid_collectiveLdtt_withReprimand() {
            UnitEvaluationSnapshot snapshot = UnitEvaluationSnapshot.builder()
                    .unitId("K_CNTT")
                    .totalStaffCount(10)
                    .completedTaskStaffCount(10)
                    .ldttStaffCount(8)
                    .maxStaffDisciplineSeverity(DisciplineSeverity.REPRIMAND) // Khiển trách
                    .build();

            EligibilityResult result = EligibilityEngine.evaluateUnitLdtt(snapshot, defaultRules);

            assertTrue(result.eligible());
        }

        @Test
        @DisplayName("Tập thể LĐXS: Hợp lệ khi đạt LĐTT + có 1 CSTĐCS + không ai bị kỷ luật")
        void valid_collectiveLdxs() {
            UnitEvaluationSnapshot snapshot = UnitEvaluationSnapshot.builder()
                    .unitId("K_CNTT")
                    .totalStaffCount(10)
                    .completedTaskStaffCount(10)
                    .ldttStaffCount(8)
                    .cstdcsStaffCount(1)
                    .maxStaffDisciplineSeverity(DisciplineSeverity.NONE)
                    .build();

            EligibilityResult result = EligibilityEngine.evaluateUnitLdxs(snapshot, defaultRules);

            assertTrue(result.eligible());
            assertEquals(AwardTitle.TITLE_LDXS_TT, result.awardTitle());
        }

        @Test
        @DisplayName("Tập thể LĐXS: Loại bỏ do không có cá nhân nào đạt CSTĐCS")
        void invalid_collectiveLdxs_noCstdcs() {
            UnitEvaluationSnapshot snapshot = UnitEvaluationSnapshot.builder()
                    .unitId("K_CNTT")
                    .totalStaffCount(10)
                    .completedTaskStaffCount(10)
                    .ldttStaffCount(8)
                    .cstdcsStaffCount(0) // Không có CSTĐCS
                    .maxStaffDisciplineSeverity(DisciplineSeverity.NONE)
                    .build();

            EligibilityResult result = EligibilityEngine.evaluateUnitLdxs(snapshot, defaultRules);

            assertFalse(result.eligible());
            assertTrue(result.failedReasons().stream().anyMatch(r -> r.contains("Chiến sĩ thi đua cơ sở")));
        }

        @Test
        @DisplayName("Tập thể LĐXS: Loại bỏ do có cá nhân bị Khiển trách (LĐXS cấm mọi kỷ luật)")
        void invalid_collectiveLdxs_withReprimand() {
            UnitEvaluationSnapshot snapshot = UnitEvaluationSnapshot.builder()
                    .unitId("K_CNTT")
                    .totalStaffCount(10)
                    .completedTaskStaffCount(10)
                    .ldttStaffCount(8)
                    .cstdcsStaffCount(1)
                    .maxStaffDisciplineSeverity(DisciplineSeverity.REPRIMAND) // Bị loại đối với LĐXS
                    .build();

            EligibilityResult result = EligibilityEngine.evaluateUnitLdxs(snapshot, defaultRules);

            assertFalse(result.eligible());
            assertTrue(result.failedReasons().stream().anyMatch(r -> r.contains("bị xử lý kỷ luật")));
        }
    }
}

