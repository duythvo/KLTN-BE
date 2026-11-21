package fit.iuh.evaluation.engine;

import fit.iuh.evaluation.engine.dto.EligibilityResult;
import fit.iuh.evaluation.engine.dto.PersonalEvaluationSnapshot;
import fit.iuh.evaluation.engine.dto.RuleSetConfigSnapshot;
import fit.iuh.evaluation.engine.dto.UnitEvaluationSnapshot;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.engine.enums.AwardTitle;
import fit.iuh.evaluation.engine.enums.CstdcsBasis;
import fit.iuh.evaluation.engine.enums.DisciplineSeverity;
import fit.iuh.evaluation.engine.enums.EligibilityStatus;
import fit.iuh.evaluation.engine.enums.MonthlyRatingGrade;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static fit.iuh.evaluation.engine.enums.AnnualEvaluationRating.HOAN_THANH_NHIEM_VU;
import static fit.iuh.evaluation.engine.enums.AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU;
import static fit.iuh.evaluation.engine.enums.AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU;
import static org.junit.jupiter.api.Assertions.*;

/**
 * Test case theo docs/phases/PHASE-09 mục 6 — mỗi test ghi căn cứ trang CV 882/ĐHCN-TCHC.
 */
@DisplayName("Eligibility Engine — chuẩn CV 882")
class EligibilityEngineTest {

    private final RuleSetConfigSnapshot rules = RuleSetConfigSnapshot.defaultCv882();

    private static List<MonthlyRatingGrade> months(Object... gradeAndCount) {
        List<MonthlyRatingGrade> list = new ArrayList<>();
        for (int i = 0; i < gradeAndCount.length; i += 2) {
            MonthlyRatingGrade g = (MonthlyRatingGrade) gradeAndCount[i];
            int n = (Integer) gradeAndCount[i + 1];
            for (int k = 0; k < n; k++) list.add(g);
        }
        return list;
    }

    private static PersonalEvaluationSnapshot.Builder person(AnnualEvaluationRating rating, List<MonthlyRatingGrade> grades) {
        return PersonalEvaluationSnapshot.builder()
                .staffId("NV")
                .annualRating(rating)
                .monthlyRatings(grades)
                .maxDisciplineSeverity(DisciplineSeverity.NONE)
                .workingMonths(12)
                .missingMonths(12 - grades.size());
    }

    private static boolean anyReason(EligibilityResult r, String fragment) {
        return r.failedReasons().stream().anyMatch(s -> s.contains(fragment));
    }

    private static boolean anyPending(EligibilityResult r, String fragment) {
        return r.pendingReasons().stream().anyMatch(s -> s.contains(fragment));
    }

    // =====================================================================
    @Nested
    @DisplayName("Lao động tiên tiến cá nhân (CV 882 tr.4–5)")
    class PersonalLdtt {

        @Test
        @DisplayName("12 tháng A, HTTNV, không kỷ luật → ELIGIBLE")
        void fullA() {
            EligibilityResult r = EligibilityEngine.evaluatePersonalLdtt(
                    person(HOAN_THANH_TOT_NHIEM_VU, months(MonthlyRatingGrade.A, 12)).build(), rules);
            assertEquals(EligibilityStatus.ELIGIBLE, r.status());
            assertTrue(r.eligible());
            assertEquals(AwardTitle.TITLE_LDTT_CN, r.awardTitle());
        }

        @Test
        @DisplayName("TC-03 phần LĐTT: 11 tháng A + 1 tháng B → ELIGIBLE")
        void elevenAOneB() {
            EligibilityResult r = EligibilityEngine.evaluatePersonalLdtt(
                    person(HOAN_THANH_TOT_NHIEM_VU, months(MonthlyRatingGrade.A, 11, MonthlyRatingGrade.B, 1)).build(), rules);
            assertEquals(EligibilityStatus.ELIGIBLE, r.status());
        }

        @Test
        @DisplayName("10 tháng A + 2 tháng B (đủ dữ liệu) → INELIGIBLE: thiếu tháng A")
        void tenA() {
            EligibilityResult r = EligibilityEngine.evaluatePersonalLdtt(
                    person(HOAN_THANH_TOT_NHIEM_VU, months(MonthlyRatingGrade.A, 10, MonthlyRatingGrade.B, 2)).build(), rules);
            assertEquals(EligibilityStatus.INELIGIBLE, r.status());
            assertTrue(anyReason(r, "Không đủ 11 tháng xếp loại A (đạt 10/11"));
        }

        @Test
        @DisplayName("TC-01: mới tuyển, làm 4 tháng → INELIGIBLE (dưới 06 tháng, tr.5)")
        void newHireUnderSixMonths() {
            EligibilityResult r = EligibilityEngine.evaluatePersonalLdtt(
                    person(HOAN_THANH_TOT_NHIEM_VU, months(MonthlyRatingGrade.A, 4))
                            .newHire(true).workingMonths(4).missingMonths(0).build(), rules);
            assertEquals(EligibilityStatus.INELIGIBLE, r.status());
            assertTrue(anyReason(r, "dưới 06 tháng"));
        }

        @Test
        @DisplayName("TC-01b (D-1): mới tuyển, làm 8 tháng, cả 8 tháng A → INELIGIBLE (không đủ 11 tháng A)")
        void newHireEightMonthsAllA() {
            EligibilityResult r = EligibilityEngine.evaluatePersonalLdtt(
                    person(HOAN_THANH_TOT_NHIEM_VU, months(MonthlyRatingGrade.A, 8))
                            .newHire(true).workingMonths(8).missingMonths(0).build(), rules);
            assertEquals(EligibilityStatus.INELIGIBLE, r.status());
            assertTrue(anyReason(r, "đạt 8/11"));
            assertFalse(anyReason(r, "dưới 06 tháng"));
        }

        @Test
        @DisplayName("Cán bộ cũ không bị áp quy định 'mới tuyển dưới 6 tháng'")
        void notNewHireIgnoresSixMonthRule() {
            EligibilityResult r = EligibilityEngine.evaluatePersonalLdtt(
                    person(HOAN_THANH_TOT_NHIEM_VU, months(MonthlyRatingGrade.A, 12)).newHire(false).workingMonths(12).build(), rules);
            assertFalse(anyReason(r, "dưới 06 tháng"));
        }

        @Test
        @DisplayName("TC-02: 7 tháng A + 5 tháng nghỉ thai sản → ELIGIBLE (thai sản được tính, tr.5)")
        void maternityCounts() {
            EligibilityResult r = EligibilityEngine.evaluatePersonalLdtt(
                    person(HOAN_THANH_TOT_NHIEM_VU, months(MonthlyRatingGrade.A, 7, MonthlyRatingGrade.NGHI_THAI_SAN, 5)).build(), rules);
            assertEquals(EligibilityStatus.ELIGIBLE, r.status());
            assertEquals(12, r.metrics().get("achievedMonths"));
        }

        @Test
        @DisplayName("D-3: 10 tháng A + 2 tháng nghỉ ốm → INELIGIBLE (nghỉ ốm không được miễn trừ)")
        void sickLeaveDoesNotCount() {
            EligibilityResult r = EligibilityEngine.evaluatePersonalLdtt(
                    person(HOAN_THANH_TOT_NHIEM_VU, months(MonthlyRatingGrade.A, 10, MonthlyRatingGrade.NGHI_OM, 2)).build(), rules);
            assertEquals(EligibilityStatus.INELIGIBLE, r.status());
        }

        @Test
        @DisplayName("Có 1 tháng C dù đủ 11 tháng A → INELIGIBLE (tr.4)")
        void monthC() {
            EligibilityResult r = EligibilityEngine.evaluatePersonalLdtt(
                    person(HOAN_THANH_TOT_NHIEM_VU, months(MonthlyRatingGrade.A, 11, MonthlyRatingGrade.C, 1)).build(), rules);
            assertEquals(EligibilityStatus.INELIGIBLE, r.status());
            assertTrue(anyReason(r, "xếp loại C hoặc D"));
        }

        @Test
        @DisplayName("TC-09: bị kỷ luật khiển trách → INELIGIBLE (tr.5)")
        void reprimand() {
            EligibilityResult r = EligibilityEngine.evaluatePersonalLdtt(
                    person(HOAN_THANH_TOT_NHIEM_VU, months(MonthlyRatingGrade.A, 12))
                            .maxDisciplineSeverity(DisciplineSeverity.REPRIMAND).build(), rules);
            assertEquals(EligibilityStatus.INELIGIBLE, r.status());
            assertTrue(anyReason(r, "khiển trách"));
        }

        @Test
        @DisplayName("Tự xếp loại Hoàn thành nhiệm vụ → INELIGIBLE (yêu cầu HTTNV trở lên, tr.4)")
        void ratingBelowGood() {
            EligibilityResult r = EligibilityEngine.evaluatePersonalLdtt(
                    person(HOAN_THANH_NHIEM_VU, months(MonthlyRatingGrade.A, 12)).build(), rules);
            assertEquals(EligibilityStatus.INELIGIBLE, r.status());
        }

        @Test
        @DisplayName("TC-08: 10 tháng A, tháng 7 chưa ban hành → PENDING_DATA")
        void tenAOneMissing() {
            EligibilityResult r = EligibilityEngine.evaluatePersonalLdtt(
                    person(HOAN_THANH_TOT_NHIEM_VU, months(MonthlyRatingGrade.A, 10, MonthlyRatingGrade.B, 1)).build(), rules);
            assertEquals(EligibilityStatus.PENDING_DATA, r.status());
            assertFalse(r.eligible());
            assertTrue(anyPending(r, "Còn 1 tháng chưa có kết quả"));
        }

        @Test
        @DisplayName("Biên thiếu dữ liệu: 9A+1B còn 2 tháng → PENDING_DATA; 8A+2B còn 2 tháng → INELIGIBLE")
        void boundaryMissing() {
            // achieved 9 + missing 2 = 11 → vẫn có thể đạt → PENDING_DATA
            EligibilityResult pending = EligibilityEngine.evaluatePersonalLdtt(
                    person(HOAN_THANH_TOT_NHIEM_VU, months(MonthlyRatingGrade.A, 9, MonthlyRatingGrade.B, 1)).build(), rules);
            assertEquals(EligibilityStatus.PENDING_DATA, pending.status());
            // achieved 8 + missing 2 = 10 < 11 → chắc chắn không đạt
            EligibilityResult failed = EligibilityEngine.evaluatePersonalLdtt(
                    person(HOAN_THANH_TOT_NHIEM_VU, months(MonthlyRatingGrade.A, 8, MonthlyRatingGrade.B, 2)).build(), rules);
            assertEquals(EligibilityStatus.INELIGIBLE, failed.status());
        }

        @Test
        @DisplayName("Chưa có mức xếp loại năm → PENDING_DATA")
        void noAnnualRating() {
            EligibilityResult r = EligibilityEngine.evaluatePersonalLdtt(
                    person(null, months(MonthlyRatingGrade.A, 12)).build(), rules);
            assertEquals(EligibilityStatus.PENDING_DATA, r.status());
        }

        @Test
        @DisplayName("Vi phạm cứng thắng thiếu dữ liệu: có tháng C và còn tháng chưa ban hành → INELIGIBLE, không có pendingReasons")
        void hardFailBeatsPending() {
            EligibilityResult r = EligibilityEngine.evaluatePersonalLdtt(
                    person(HOAN_THANH_TOT_NHIEM_VU, months(MonthlyRatingGrade.A, 10, MonthlyRatingGrade.C, 1)).build(), rules);
            assertEquals(EligibilityStatus.INELIGIBLE, r.status());
            assertTrue(r.pendingReasons().isEmpty());
        }

        @Test
        @DisplayName("Giảng viên chưa hoàn thành NCKH → INELIGIBLE (tr.6; dữ liệu chưa tích hợp, rule vẫn giữ)")
        void facultyNckh() {
            EligibilityResult r = EligibilityEngine.evaluatePersonalLdtt(
                    person(HOAN_THANH_TOT_NHIEM_VU, months(MonthlyRatingGrade.A, 12))
                            .isFacultyMember(true).nckhQuotaMet(false).build(), rules);
            assertEquals(EligibilityStatus.INELIGIBLE, r.status());
            assertTrue(anyReason(r, "nghiên cứu khoa học"));
        }
    }

    // =====================================================================
    @Nested
    @DisplayName("Chiến sĩ thi đua cơ sở (CV 882 tr.5–6)")
    class PersonalCstdcs {

        @Test
        @DisplayName("TC-05: 12 tháng A, HTXSNV, không sáng kiến → ELIGIBLE, basis EXCELLENT")
        void excellentWithoutInnovation() {
            EligibilityResult r = EligibilityEngine.evaluatePersonalCstdcs(
                    person(HOAN_THANH_XUAT_SAC_NHIEM_VU, months(MonthlyRatingGrade.A, 12)).build(), rules);
            assertEquals(EligibilityStatus.ELIGIBLE, r.status());
            assertEquals(CstdcsBasis.EXCELLENT, r.basis());
            assertEquals(AwardTitle.TITLE_CSTDCS, r.awardTitle());
        }

        @Test
        @DisplayName("TC-04: 12 tháng A, HTTNV, có sáng kiến được công nhận → ELIGIBLE, basis INNOVATION")
        void goodWithInnovation() {
            EligibilityResult r = EligibilityEngine.evaluatePersonalCstdcs(
                    person(HOAN_THANH_TOT_NHIEM_VU, months(MonthlyRatingGrade.A, 12)).hasApprovedInnovation(true).build(), rules);
            assertEquals(EligibilityStatus.ELIGIBLE, r.status());
            assertEquals(CstdcsBasis.INNOVATION, r.basis());
        }

        @Test
        @DisplayName("HTXSNV và có sáng kiến → basis ưu tiên EXCELLENT")
        void excellentAndInnovation() {
            EligibilityResult r = EligibilityEngine.evaluatePersonalCstdcs(
                    person(HOAN_THANH_XUAT_SAC_NHIEM_VU, months(MonthlyRatingGrade.A, 12)).hasApprovedInnovation(true).build(), rules);
            assertEquals(CstdcsBasis.EXCELLENT, r.basis());
        }

        @Test
        @DisplayName("TC-06: 12 tháng A, HTTNV, không sáng kiến → INELIGIBLE")
        void goodWithoutInnovation() {
            EligibilityResult r = EligibilityEngine.evaluatePersonalCstdcs(
                    person(HOAN_THANH_TOT_NHIEM_VU, months(MonthlyRatingGrade.A, 12)).build(), rules);
            assertEquals(EligibilityStatus.INELIGIBLE, r.status());
            assertNull(r.basis());
            assertTrue(anyReason(r, "Hoàn thành xuất sắc nhiệm vụ\" và chưa có sáng kiến"));
        }

        @Test
        @DisplayName("TC-03: 11 tháng A + 1 tháng B, HTXSNV → INELIGIBLE (có tháng từ B trở xuống)")
        void oneMonthB() {
            EligibilityResult r = EligibilityEngine.evaluatePersonalCstdcs(
                    person(HOAN_THANH_XUAT_SAC_NHIEM_VU, months(MonthlyRatingGrade.A, 11, MonthlyRatingGrade.B, 1)).build(), rules);
            assertEquals(EligibilityStatus.INELIGIBLE, r.status());
            assertTrue(anyReason(r, "dưới A"));
        }

        @Test
        @DisplayName("TC-03b: 11 tháng A + 1 tháng nghỉ ốm → LĐTT đạt nhưng CSTĐCS INELIGIBLE")
        void oneMonthSick() {
            PersonalEvaluationSnapshot s = person(HOAN_THANH_XUAT_SAC_NHIEM_VU,
                    months(MonthlyRatingGrade.A, 11, MonthlyRatingGrade.NGHI_OM, 1)).build();
            assertEquals(EligibilityStatus.ELIGIBLE, EligibilityEngine.evaluatePersonalLdtt(s, rules).status());
            assertEquals(EligibilityStatus.INELIGIBLE, EligibilityEngine.evaluatePersonalCstdcs(s, rules).status());
        }

        @Test
        @DisplayName("TC-02: 7 tháng A + 5 tháng thai sản, HTXSNV → CSTĐCS không bị chặn bởi tháng thai sản")
        void maternityDoesNotBlock() {
            EligibilityResult r = EligibilityEngine.evaluatePersonalCstdcs(
                    person(HOAN_THANH_XUAT_SAC_NHIEM_VU, months(MonthlyRatingGrade.A, 7, MonthlyRatingGrade.NGHI_THAI_SAN, 5)).build(), rules);
            assertEquals(EligibilityStatus.ELIGIBLE, r.status());
        }

        @Test
        @DisplayName("TC-07: 11 tháng A, tháng 7 chưa ban hành → LĐTT ELIGIBLE, CSTĐCS PENDING_DATA")
        void elevenAOneMissing() {
            PersonalEvaluationSnapshot s = person(HOAN_THANH_XUAT_SAC_NHIEM_VU, months(MonthlyRatingGrade.A, 11)).build();
            assertEquals(EligibilityStatus.ELIGIBLE, EligibilityEngine.evaluatePersonalLdtt(s, rules).status());
            EligibilityResult r = EligibilityEngine.evaluatePersonalCstdcs(s, rules);
            assertEquals(EligibilityStatus.PENDING_DATA, r.status());
            assertEquals(CstdcsBasis.EXCELLENT, r.basis());
            assertTrue(anyPending(r, "tất cả các tháng đạt loại A"));
        }

        @Test
        @DisplayName("Không đạt LĐTT (kỷ luật) → CSTĐCS INELIGIBLE kèm lý do LĐTT")
        void ldttFailurePropagates() {
            EligibilityResult r = EligibilityEngine.evaluatePersonalCstdcs(
                    person(HOAN_THANH_XUAT_SAC_NHIEM_VU, months(MonthlyRatingGrade.A, 12))
                            .maxDisciplineSeverity(DisciplineSeverity.REPRIMAND).build(), rules);
            assertEquals(EligibilityStatus.INELIGIBLE, r.status());
            assertTrue(anyReason(r, "Không đạt tiêu chuẩn Lao động tiên tiến"));
        }
    }

    // =====================================================================
    @Nested
    @DisplayName("Tập thể LĐTT & LĐXS (CV 882 tr.2–4)")
    class Collective {

        private UnitEvaluationSnapshot.Builder unit(AnnualEvaluationRating rating) {
            return UnitEvaluationSnapshot.builder()
                    .unitId("K_CNTT").unitName("Khoa CNTT")
                    .unitRating(rating)
                    .totalStaffCount(10).completedTaskStaffCount(10)
                    .ldttStaffCount(8).cstdcsStaffCount(1)
                    .maxStaffDisciplineSeverity(DisciplineSeverity.NONE);
        }

        @Test
        @DisplayName("Tập thể LĐTT: HTTNV, 80% LĐTT, không kỷ luật → ELIGIBLE")
        void ldttValid() {
            EligibilityResult r = EligibilityEngine.evaluateUnitLdtt(unit(HOAN_THANH_TOT_NHIEM_VU).build(), rules);
            assertEquals(EligibilityStatus.ELIGIBLE, r.status());
            assertEquals(AwardTitle.TITLE_LDTT_TT, r.awardTitle());
        }

        @Test
        @DisplayName("TC-U1: HTTNV, 70% LĐTT, có 1 người không hoàn thành nhiệm vụ → LĐTT ELIGIBLE, LĐXS INELIGIBLE")
        void u1() {
            UnitEvaluationSnapshot s = unit(HOAN_THANH_TOT_NHIEM_VU).completedTaskStaffCount(9).ldttStaffCount(7).build();
            assertEquals(EligibilityStatus.ELIGIBLE, EligibilityEngine.evaluateUnitLdtt(s, rules).status());
            EligibilityResult ldxs = EligibilityEngine.evaluateUnitLdxs(s, rules);
            assertEquals(EligibilityStatus.INELIGIBLE, ldxs.status());
            assertTrue(anyReason(ldxs, "yêu cầu 100%"));
        }

        @Test
        @DisplayName("TC-U2: HTXSNV, 100%, 75% LĐTT, 1 CSTĐCS, có người bị khiển trách → LĐXS ELIGIBLE (chỉ chặn từ cảnh cáo)")
        void u2() {
            UnitEvaluationSnapshot s = UnitEvaluationSnapshot.builder()
                    .unitRating(HOAN_THANH_XUAT_SAC_NHIEM_VU)
                    .totalStaffCount(20).completedTaskStaffCount(20).ldttStaffCount(15).cstdcsStaffCount(1)
                    .maxStaffDisciplineSeverity(DisciplineSeverity.REPRIMAND).build();
            assertEquals(EligibilityStatus.ELIGIBLE, EligibilityEngine.evaluateUnitLdxs(s, rules).status());
            assertEquals(EligibilityStatus.ELIGIBLE, EligibilityEngine.evaluateUnitLdtt(s, rules).status());
        }

        @Test
        @DisplayName("TC-U3: như TC-U2 nhưng có người bị cảnh cáo → LĐTT và LĐXS đều INELIGIBLE")
        void u3() {
            UnitEvaluationSnapshot s = unit(HOAN_THANH_XUAT_SAC_NHIEM_VU).maxStaffDisciplineSeverity(DisciplineSeverity.WARNING).build();
            assertTrue(anyReason(EligibilityEngine.evaluateUnitLdtt(s, rules), "cảnh cáo"));
            assertTrue(anyReason(EligibilityEngine.evaluateUnitLdxs(s, rules), "cảnh cáo"));
            assertEquals(EligibilityStatus.INELIGIBLE, EligibilityEngine.evaluateUnitLdtt(s, rules).status());
            assertEquals(EligibilityStatus.INELIGIBLE, EligibilityEngine.evaluateUnitLdxs(s, rules).status());
        }

        @Test
        @DisplayName("TC-U4: HTXSNV đủ điều kiện khác nhưng không có ai đạt CSTĐCS → LĐXS INELIGIBLE")
        void u4() {
            EligibilityResult r = EligibilityEngine.evaluateUnitLdxs(unit(HOAN_THANH_XUAT_SAC_NHIEM_VU).cstdcsStaffCount(0).build(), rules);
            assertEquals(EligibilityStatus.INELIGIBLE, r.status());
            assertTrue(anyReason(r, "Chiến sĩ thi đua cơ sở"));
        }

        @Test
        @DisplayName("TC-U5: đơn vị chỉ đạt HTNV → Tập thể LĐTT INELIGIBLE")
        void u5() {
            EligibilityResult r = EligibilityEngine.evaluateUnitLdtt(unit(HOAN_THANH_NHIEM_VU).build(), rules);
            assertEquals(EligibilityStatus.INELIGIBLE, r.status());
            assertTrue(anyReason(r, "Hoàn thành tốt nhiệm vụ"));
        }

        @Test
        @DisplayName("Đơn vị HTTNV xét LĐXS → INELIGIBLE (yêu cầu HTXSNV)")
        void ldxsRequiresExcellent() {
            EligibilityResult r = EligibilityEngine.evaluateUnitLdxs(unit(HOAN_THANH_TOT_NHIEM_VU).build(), rules);
            assertEquals(EligibilityStatus.INELIGIBLE, r.status());
            assertTrue(anyReason(r, "Hoàn thành xuất sắc nhiệm vụ"));
        }

        @Test
        @DisplayName("Tỷ lệ LĐTT 60% → Tập thể LĐTT INELIGIBLE")
        void lowLdttPercentage() {
            EligibilityResult r = EligibilityEngine.evaluateUnitLdtt(unit(HOAN_THANH_TOT_NHIEM_VU).ldttStaffCount(6).build(), rules);
            assertEquals(EligibilityStatus.INELIGIBLE, r.status());
            assertTrue(anyReason(r, "chưa đủ 70%"));
        }

        @Test
        @DisplayName("Đơn vị chưa có mức xếp loại → PENDING_DATA")
        void unitRatingMissing() {
            assertEquals(EligibilityStatus.PENDING_DATA, EligibilityEngine.evaluateUnitLdtt(unit(null).build(), rules).status());
            assertEquals(EligibilityStatus.PENDING_DATA, EligibilityEngine.evaluateUnitLdxs(unit(null).build(), rules).status());
        }

        @Test
        @DisplayName("Đơn vị không có nhân sự → INELIGIBLE")
        void emptyUnit() {
            UnitEvaluationSnapshot s = unit(HOAN_THANH_TOT_NHIEM_VU).totalStaffCount(0).completedTaskStaffCount(0).ldttStaffCount(0).build();
            assertEquals(EligibilityStatus.INELIGIBLE, EligibilityEngine.evaluateUnitLdtt(s, rules).status());
        }
    }

    // =====================================================================
    @Nested
    @DisplayName("Trần 15% CSTĐCS đơn vị (Integer Math)")
    class UnitCeiling {

        @Test
        @DisplayName("Dưới 7 → 0; 7–13 → 1; 14–19 → 2; 20 → 3; 100 → 15")
        void floorRounding() {
            assertEquals(0, EligibilityEngine.calculateUnitCstdcsCeiling(0, rules));
            assertEquals(0, EligibilityEngine.calculateUnitCstdcsCeiling(6, rules));
            assertEquals(1, EligibilityEngine.calculateUnitCstdcsCeiling(7, rules));
            assertEquals(1, EligibilityEngine.calculateUnitCstdcsCeiling(13, rules));
            assertEquals(2, EligibilityEngine.calculateUnitCstdcsCeiling(14, rules));
            assertEquals(2, EligibilityEngine.calculateUnitCstdcsCeiling(19, rules));
            assertEquals(3, EligibilityEngine.calculateUnitCstdcsCeiling(20, rules));
            assertEquals(15, EligibilityEngine.calculateUnitCstdcsCeiling(100, rules));
        }
    }
}
