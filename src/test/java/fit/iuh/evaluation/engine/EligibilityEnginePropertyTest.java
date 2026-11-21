package fit.iuh.evaluation.engine;

import fit.iuh.evaluation.engine.dto.EligibilityResult;
import fit.iuh.evaluation.engine.dto.PersonalEvaluationSnapshot;
import fit.iuh.evaluation.engine.dto.RuleSetConfigSnapshot;
import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.engine.enums.DisciplineSeverity;
import fit.iuh.evaluation.engine.enums.MonthlyRatingGrade;
import net.jqwik.api.*;
import net.jqwik.api.constraints.IntRange;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Kiểm thử dựa trên thuộc tính (Property-Based Testing) bằng jqwik.
 * Sinh ngẫu nhiên hàng nghìn trường hợp biên để chứng minh các bất biến toán học (Invariants)
 * của Động cơ Quy tắc EligibilityEngine.
 */
class EligibilityEnginePropertyTest {

    private final RuleSetConfigSnapshot defaultRules = RuleSetConfigSnapshot.defaultCv882();

    @Property(tries = 1000)
    @Label("Bất biến trần 15%: Quota CSTĐCS luôn không vượt quá 15% số LĐTT (làm tròn xuống)")
    void cstdcsCeilingNeverExceedsFifteenPercent(@ForAll @IntRange(min = 0, max = 10000) int ldttCount) {
        int quota = EligibilityEngine.calculateUnitCstdcsCeiling(ldttCount, defaultRules);

        assertTrue(quota >= 0, "Quota không bao giờ âm");
        assertTrue(quota <= (ldttCount * 15L) / 100, "Quota luôn <= floor(ldttCount * 15 / 100)");

        if (ldttCount < 7) {
            assertEquals(0, quota, "Dưới 7 LĐTT thì trần CSTĐCS bắt buộc phải bằng 0");
        }
    }

    @Property(tries = 500)
    @Label("Bất biến Kỷ luật: Nếu cá nhân bị kỷ luật từ Khiển trách trở lên thì không bao giờ đạt LĐTT")
    void disciplineAlwaysDisqualifiesLdtt(
            @ForAll("disciplinesAboveNone") DisciplineSeverity discipline,
            @ForAll @IntRange(min = 10, max = 12) int countA
    ) {
        List<MonthlyRatingGrade> grades = new ArrayList<>();
        for (int i = 0; i < countA; i++) grades.add(MonthlyRatingGrade.A);
        while (grades.size() < 12) grades.add(MonthlyRatingGrade.B);

        PersonalEvaluationSnapshot snapshot = PersonalEvaluationSnapshot.builder()
                .staffId("PROP_TEST")
                .annualRating(AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU)
                .monthlyRatings(grades)
                .maxDisciplineSeverity(discipline)
                .build();

        EligibilityResult result = EligibilityEngine.evaluatePersonalLdtt(snapshot, defaultRules);

        assertFalse(result.eligible(), "Khi có kỷ luật >= Khiển trách, cá nhân tuyệt đối không được đạt LĐTT");
    }

    @Property(tries = 500)
    @Label("Bất biến Tháng loại C/D: Nếu có bất kỳ tháng nào xếp loại C hoặc D thì không bao giờ đạt LĐTT")
    void anyMonthCOrDAlwaysDisqualifiesLdtt(
            @ForAll @IntRange(min = 1, max = 5) int badMonths,
            @ForAll("badGrades") MonthlyRatingGrade badGrade
    ) {
        List<MonthlyRatingGrade> grades = new ArrayList<>();
        for (int i = 0; i < badMonths; i++) {
            grades.add(badGrade);
        }
        while (grades.size() < 12) {
            grades.add(MonthlyRatingGrade.A);
        }

        PersonalEvaluationSnapshot snapshot = PersonalEvaluationSnapshot.builder()
                .staffId("PROP_TEST_MONTH")
                .annualRating(AnnualEvaluationRating.HOAN_THANH_XUAT_SAC_NHIEM_VU)
                .monthlyRatings(grades)
                .maxDisciplineSeverity(DisciplineSeverity.NONE)
                .build();

        EligibilityResult result = EligibilityEngine.evaluatePersonalLdtt(snapshot, defaultRules);

        assertFalse(result.eligible(), "Khi có tháng C hoặc D, cá nhân tuyệt đối không được đạt LĐTT theo quy chế CV 882");
    }

    @Property(tries = 500)
    @Label("Bất biến Thai sản (CV 882 tr.5): thay tháng A bằng tháng nghỉ thai sản không làm thay đổi kết quả LĐTT")
    void maternityMonthsAreEquivalentToA(
            @ForAll @IntRange(min = 0, max = 12) int countA,
            @ForAll @IntRange(min = 0, max = 12) int maternityOutOfA
    ) {
        int maternity = Math.min(maternityOutOfA, countA);
        List<MonthlyRatingGrade> allA = new ArrayList<>();
        List<MonthlyRatingGrade> withMaternity = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            MonthlyRatingGrade g = i < countA ? MonthlyRatingGrade.A : MonthlyRatingGrade.B;
            allA.add(g);
            withMaternity.add(i < maternity ? MonthlyRatingGrade.NGHI_THAI_SAN : g);
        }

        PersonalEvaluationSnapshot base = PersonalEvaluationSnapshot.builder()
                .annualRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)
                .monthlyRatings(allA)
                .build();
        PersonalEvaluationSnapshot leave = PersonalEvaluationSnapshot.builder()
                .annualRating(AnnualEvaluationRating.HOAN_THANH_TOT_NHIEM_VU)
                .monthlyRatings(withMaternity)
                .build();

        assertEquals(EligibilityEngine.evaluatePersonalLdtt(base, defaultRules).status(),
                EligibilityEngine.evaluatePersonalLdtt(leave, defaultRules).status());
    }

    @Provide
    Arbitrary<DisciplineSeverity> disciplinesAboveNone() {
        return Arbitraries.of(
                DisciplineSeverity.REPRIMAND,
                DisciplineSeverity.WARNING,
                DisciplineSeverity.DEMOTION,
                DisciplineSeverity.DISMISSAL
        );
    }

    @Provide
    Arbitrary<MonthlyRatingGrade> badGrades() {
        return Arbitraries.of(MonthlyRatingGrade.C, MonthlyRatingGrade.D);
    }
}

