package fit.iuh.innovation.service;

import static org.assertj.core.api.Assertions.assertThat;

import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.service.innovation.InnovationHistoryService;
import fit.iuh.innovation.service.innovation.MyScheduleService;
import fit.iuh.innovation.service.innovation.impl.InnovationHistoryServiceImpl;
import fit.iuh.innovation.service.innovation.impl.MyScheduleServiceImpl;
import fit.iuh.innovation.service.innovation.support.PhaseChangeNotifier;
import java.lang.reflect.Method;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import org.junit.jupiter.api.Test;

/** Góp ý 12-15b: thông báo đổi lịch, lịch của tôi, lịch sử hồ sơ. */
class PhaseScheduleFeedbackTest {

    private static Date d(String iso) {
        return Date.from(LocalDate.parse(iso).atStartOfDay(ZoneId.systemDefault()).toInstant());
    }

    @Test
    @SuppressWarnings("unchecked")
    void phaseChangesListsOnlyChangedPhases() throws Exception {
        Method m =
                PhaseChangeNotifier.class.getDeclaredMethod("phaseChanges", Map.class, Map.class);
        m.setAccessible(true);
        var a =
                new PhaseChangeNotifier.PhaseDates(
                        "Nộp sáng kiến", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 15));
        var b =
                new PhaseChangeNotifier.PhaseDates(
                        "Chấm cấp Khoa", LocalDate.of(2026, 12, 16), LocalDate.of(2026, 12, 22));
        var aLater =
                new PhaseChangeNotifier.PhaseDates(
                        "Nộp sáng kiến", LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 20));

        List<String> same =
                (List<String>) m.invoke(null, Map.of("s", a, "k", b), Map.of("s", a, "k", b));
        assertThat(same).isEmpty();

        List<String> moved =
                (List<String>) m.invoke(null, Map.of("s", a, "k", b), Map.of("s", aLater, "k", b));
        assertThat(moved)
                .containsExactly(
                        "Nộp sáng kiến: 01/12/2026 – 20/12/2026 (trước 01/12/2026 – 15/12/2026)");
    }

    @Test
    void myScheduleUsesFacultyDatesAndNextDeadline() {
        var round =
                InnovationRound.builder()
                        .id("r1")
                        .name("Đợt 1")
                        .innovationRoundStatus(InnovationRoundStatus.ACTIVE)
                        .innovationPhases(new HashSet<>())
                        .departmentSchedules(new HashSet<>())
                        .build();
        round.getInnovationPhases()
                .add(
                        InnovationPhase.builder()
                                .id("p1")
                                .name("Nộp sáng kiến")
                                .phaseType(PhaseTypeEnum.SUBMISSION)
                                .startDate(d("2026-12-01"))
                                .endDate(d("2026-12-10"))
                                .phaseOrder(1)
                                .build());
        round.getInnovationPhases()
                .add(
                        InnovationPhase.builder()
                                .id("p2")
                                .name("Chấm cấp Khoa")
                                .phaseType(PhaseTypeEnum.SCORING)
                                .reviewCouncilLevel(ReviewCouncilLevelEnum.KHOA)
                                .startDate(d("2026-12-11"))
                                .endDate(d("2026-12-22"))
                                .phaseOrder(2)
                                .build());
        var dept = new fit.iuh.shared.entity.Department();
        dept.setId("cntt");
        dept.setDepartmentName("Khoa CNTT");
        round.getDepartmentSchedules()
                .add(
                        DepartmentRoundSchedule.builder()
                                .innovationRound(round)
                                .department(dept)
                                .submissionStart(LocalDate.of(2026, 12, 1))
                                .submissionEnd(LocalDate.of(2026, 12, 14))
                                .scoringStart(LocalDate.of(2026, 12, 15))
                                .scoringEnd(LocalDate.of(2026, 12, 22))
                                .build());

        var s = invokeBuild(round, "cntt", "Khoa CNTT", LocalDate.of(2026, 12, 12));
        assertThat(s.facultySchedule()).isTrue();
        assertThat(s.phases()).hasSize(2);
        assertThat(s.phases().get(0).end())
                .isEqualTo(LocalDate.of(2026, 12, 14)); // ngày của khoa, không phải của đợt
        assertThat(s.phases().get(0).current()).isTrue();
        assertThat(s.nextDeadline().date()).isEqualTo(LocalDate.of(2026, 12, 14));
        assertThat(s.nextDeadline().daysLeft()).isEqualTo(2);
    }

    private static MyScheduleService.RoundSchedule invokeBuild(
            InnovationRound r, String dept, String name, LocalDate today) {
        try {
            Method m =
                    MyScheduleServiceImpl.class.getDeclaredMethod(
                            "build",
                            InnovationRound.class,
                            String.class,
                            String.class,
                            LocalDate.class);
            m.setAccessible(true);
            return (MyScheduleService.RoundSchedule) m.invoke(null, r, dept, name, today);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void historyHasPhaseMilestonesInOrder() throws Exception {
        var innovation =
                Innovation.builder()
                        .id("i1")
                        .isScore(true)
                        .status(InnovationStatus.PENDING_TRUONG_REVIEW)
                        .submittedAt(d("2026-12-02"))
                        .build();
        var khoa =
                Council.builder()
                        .id("c1")
                        .name("HĐ Khoa CNTT")
                        .reviewCouncilLevelEnum(ReviewCouncilLevelEnum.KHOA)
                        .status(CouncilStatus.COMPLETED)
                        .build();
        khoa.setUpdatedAt(d("2026-12-20"));
        var truong =
                Council.builder()
                        .id("c2")
                        .name("HĐ Trường")
                        .reviewCouncilLevelEnum(ReviewCouncilLevelEnum.TRUONG)
                        .status(CouncilStatus.IN_PROGRESS)
                        .build();
        var links =
                List.of(
                        CouncilInnovation.builder()
                                .council(truong)
                                .innovation(innovation)
                                .assignedAt(d("2026-12-21"))
                                .build(),
                        CouncilInnovation.builder()
                                .council(khoa)
                                .innovation(innovation)
                                .assignedAt(d("2026-12-11"))
                                .build());

        Method m =
                InnovationHistoryServiceImpl.class.getDeclaredMethod(
                        "build", Innovation.class, List.class);
        m.setAccessible(true);
        var events =
                (List<InnovationHistoryService.HistoryEvent>) m.invoke(null, innovation, links);
        assertThat(events)
                .extracting(InnovationHistoryService.HistoryEvent::label)
                .containsExactly(
                        "Nộp sáng kiến",
                        "Xếp vào Hội đồng Khoa",
                        "Hội đồng Khoa thông qua",
                        "Xếp vào Hội đồng Trường");
        assertThat(events)
                .extracting(InnovationHistoryService.HistoryEvent::step)
                .containsExactly("draft", "khoa", "khoa", "truong");
    }
}
