package fit.iuh.evaluation.template;

import fit.iuh.evaluation.entity.*;
import fit.iuh.evaluation.history.AchievementCode;
import fit.iuh.evaluation.history.AchievementRecord;
import fit.iuh.evaluation.history.AchievementRecordRepository;
import fit.iuh.evaluation.policy.EvaluationAccessPolicy;
import fit.iuh.evaluation.repository.*;
import fit.iuh.evaluation.service.SchoolReviewService;
import fit.iuh.innovation.dto.request.form.FieldSource;
import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.dto.request.form.SourceContext;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.repository.department.DepartmentRepository;
import fit.iuh.shared.repository.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class EesSystemSourceProviderTest {
    final EvaluationAccessPolicy access = mock(EvaluationAccessPolicy.class);
    final UserRepository users = mock(UserRepository.class);
    final DepartmentRepository departments = mock(DepartmentRepository.class);
    final EvaluationPeriodRepository periods = mock(EvaluationPeriodRepository.class);
    final PersonalEvaluationRepository evaluations = mock(PersonalEvaluationRepository.class);
    final EmulationDossierRepository dossiers = mock(EmulationDossierRepository.class);
    final EmulationDecisionRepository decisions = mock(EmulationDecisionRepository.class);
    final AchievementRecordRepository history = mock(AchievementRecordRepository.class);
    final SchoolReviewService school = mock(SchoolReviewService.class);
    final EesSystemSourceProvider provider = new EesSystemSourceProvider(new EesDataCatalog(), access, users, departments, periods, evaluations,
            dossiers, mock(UnitEvaluationRepository.class), decisions, mock(DisciplineRecordRepository.class), mock(PartyCellRepository.class), history, school);

    final Department cntt = Department.builder().id("d1").departmentName("Khoa CNTT").build();
    final Department other = Department.builder().id("d2").departmentName("Khoa Điện").build();
    final User head = User.builder().id("u0").fullName("Trưởng Khoa").personalId("0").department(cntt).build();
    final User an = User.builder().id("u1").fullName("Nguyễn An").personalId("1").department(cntt).build();
    final User binh = User.builder().id("u2").fullName("Trần Bình").personalId("2").department(cntt).build();
    final User chi = User.builder().id("u3").fullName("Lê Chi").personalId("3").department(other).build();
    final EvaluationPeriod period = EvaluationPeriod.builder().id("p").academicYear("2024-2025").name("Đợt 2024-2025").build();

    @BeforeEach void data() {
        for (var u : List.of(head, an, binh, chi)) when(users.findById(u.getId())).thenReturn(Optional.of(u));
        when(departments.findById("d1")).thenReturn(Optional.of(cntt));
        when(periods.findById("p")).thenReturn(Optional.of(period));
        when(access.currentUser()).thenReturn(head);
        when(access.has(any())).thenAnswer(i -> i.getArgument(0) == EvaluationAccessPolicy.UNIT);
        var dossier = EmulationDossier.builder().id("dos").period(period).departmentId("d1").unitTitleProposed("TITLE_LDTT_TT").build();
        dossier.setNominations(new ArrayList<>(List.of(
                EmulationNomination.builder().userId("u1").awardTitle("TITLE_LDTT_CN").isRecommended(true).build(),
                EmulationNomination.builder().userId("u2").awardTitle("TITLE_CSTDCS").isRecommended(true).build(),
                EmulationNomination.builder().userId("u2").awardTitle("TITLE_LDTT_CN").isRecommended(true).build(),
                EmulationNomination.builder().userId("u0").awardTitle("TITLE_LDTT_CN").isRecommended(false).build())));
        when(dossiers.findByPeriodIdAndDepartmentId("p", "d1")).thenReturn(Optional.of(dossier));
        when(evaluations.findByPeriodIdAndUserId(eq("p"), anyString())).thenReturn(Optional.empty());
    }

    static MarkerFieldSchema col(String name, String key) {
        return new MarkerFieldSchema(name, name, "text", null, null, null, null, null, null, null, 1.0, null, null, null, null, null,
                new FieldSource("system", key, null, null, null, null, null, null, null));
    }
    static MarkerFieldSchema field(String name, String type, String key, Map<String, String> params, List<MarkerFieldSchema> columns) {
        return new MarkerFieldSchema(name, name, type, null, null, null, columns, null, null, null, 1.0, null, null, null, null, null,
                new FieldSource("system", key, null, null, null, null, null, null, null, params));
    }
    static Map<String, String> award(String title, String stage) { return Map.of("title", title, "stage", stage, "scope", "UNIT"); }

    @Test void unitStageListsWhoTheMeetingRecommendedWithChosenColumns() {
        var list = field("ds", "table", "awardList", award("TITLE_LDTT_CN", "UNIT"), List.of(col("so", "stt"), col("ten", "fullName")));
        var count = field("n", "text", "awardCount", award("TITLE_CSTDCS", "UNIT"), null);
        var r = provider.resolve(List.of(list, count), new SourceContext(null, null, null, null, "p", null, null, null));
        assertEquals(List.of(Map.of("so", "1", "ten", "Nguyễn An"), Map.of("so", "2", "ten", "Trần Bình")), r.values().get("ds"));
        assertEquals("1", r.values().get("n"));
        assertTrue(r.issues().isEmpty(), r.issues().toString());
    }

    @Test void decisionStageWaitsForTheSignedDecisionThenReadsItsOfficialRows() {
        var list = field("ds", "table", "awardList", award("ALL", "DECISION"), List.of(col("ten", "fullName"), col("dh", "title")));
        var before = provider.resolve(List.of(list), new SourceContext(null, null, null, null, "p", null, null, null));
        assertEquals(List.of(), before.values().get("ds"));
        assertEquals("Đợt chưa có quyết định khen thưởng.", before.issues().get("ds"));

        when(decisions.existsByPeriodId("p")).thenReturn(true);
        when(decisions.findByPeriodId("p")).thenReturn(Optional.of(EmulationDecision.builder().decisionNumber("12/QĐ").build()));
        var rec = (java.util.function.BiFunction<String, AchievementCode, AchievementRecord>) (user, code) -> AchievementRecord.builder()
                .subjectType(AchievementRecord.SubjectType.PERSON).userId(user).code(code).kind(code.getKind()).content(code.getLabel()).build();
        when(history.findByAcademicYearAndSourceAndDecisionNumber("2024-2025", AchievementRecord.Source.SYSTEM, "12/QĐ")).thenReturn(List.of(
                rec.apply("u2", AchievementCode.LAO_DONG_TIEN_TIEN), rec.apply("u2", AchievementCode.CHIEN_SI_THI_DUA_CO_SO),
                rec.apply("u3", AchievementCode.LAO_DONG_TIEN_TIEN))); // u3: đơn vị khác
        var after = provider.resolve(List.of(list), new SourceContext(null, null, null, null, "p", null, null, null));
        assertEquals(List.of(Map.of("ten", "Trần Bình", "dh", "Lao động tiên tiến, Chiến sĩ thi đua cơ sở")), after.values().get("ds"));
    }

    @Test void schoolResultBeforeTheDecisionIsOnlyForTheSchool() {
        var list = field("ds", "table", "awardList", award("TITLE_CSTDCS", "SCHOOL"), List.of(col("ten", "fullName")));
        var r = provider.resolve(List.of(list), new SourceContext(null, null, null, null, "p", null, null, null));
        assertEquals("Kết quả Hội đồng trường chỉ công bố khi có quyết định.", r.issues().get("ds"));
        verifyNoInteractions(school);
    }

    @Test void aUnitLeaderCannotReadAnotherUnit() {
        var name = field("ten", "text", "fullName", null, null);
        assertThrows(AppException.class, () -> provider.resolve(List.of(name), new SourceContext(null, null, null, null, "p", "u3", null, null)));
        assertEquals("Nguyễn An", provider.resolve(List.of(name), new SourceContext(null, null, null, null, "p", "u1", null, null)).values().get("ten"));
    }

    @Test void pageProvidedEntriesAreLeftToTheCallingPage() {
        var r = provider.resolve(List.of(field("y", "textarea", "politicalIdeology", null, null)), new SourceContext(null, null, null, null));
        assertFalse(r.values().containsKey("y"));
    }
}
