package fit.iuh.innovation.service;

import static fit.iuh.innovation.service.InnovationRoundTestFixtures.date;
import static fit.iuh.innovation.service.InnovationRoundTestFixtures.phase;
import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.entity.DepartmentRoundSchedule;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.service.council.support.CouncilSchedule;
import fit.iuh.innovation.service.innovation.DepartmentScheduleService.Stage;
import fit.iuh.innovation.service.innovation.impl.DepartmentScheduleServiceImpl;
import fit.iuh.innovation.service.innovation.support.InnovationSchedule;
import fit.iuh.shared.entity.Department;
import fit.iuh.shared.exception.AppException;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Lịch con cấp khoa (2026-12-12): Nộp ở khoa → Chấm ở khoa trong khung QLKH, nộp trễ khi đang chấm.
 */
class DepartmentScheduleRulesTest {
    private final LocalDate today = InnovationSchedule.today();

    /**
     * Đợt đang ở giai đoạn Chấm cấp Khoa: Nộp [−10, −6], Chấm Khoa [−5, +5], Chấm Trường [+6, +9],
     * Công bố [+10, +14].
     */
    private InnovationRound round() {
        return InnovationRound.builder()
                .id("r1")
                .name("Đợt")
                .innovationRoundStatus(InnovationRoundStatus.ACTIVE)
                .innovationDecision(InnovationRoundTestFixtures.scoringDecision())
                .startDate(date(today.minusDays(10)))
                .endDate(date(today.plusDays(14)))
                .innovationPhases(
                        Set.of(
                                phase(
                                        PhaseTypeEnum.SUBMISSION,
                                        1,
                                        today.minusDays(10),
                                        today.minusDays(6),
                                        null),
                                phase(
                                        PhaseTypeEnum.SCORING,
                                        2,
                                        today.minusDays(5),
                                        today.plusDays(5),
                                        ReviewCouncilLevelEnum.KHOA),
                                phase(
                                        PhaseTypeEnum.SCORING,
                                        3,
                                        today.plusDays(6),
                                        today.plusDays(9),
                                        ReviewCouncilLevelEnum.TRUONG),
                                phase(
                                        PhaseTypeEnum.ANNOUNCEMENT,
                                        4,
                                        today.plusDays(10),
                                        today.plusDays(14),
                                        null)))
                .build();
    }

    private InnovationRound withFaculty(int subFrom, int subTo, int scoreFrom, int scoreTo) {
        InnovationRound round = round();
        round.getDepartmentSchedules()
                .add(
                        DepartmentRoundSchedule.builder()
                                .innovationRound(round)
                                .department(Department.builder().id("d1").build())
                                .submissionStart(today.plusDays(subFrom))
                                .submissionEnd(today.plusDays(subTo))
                                .scoringStart(today.plusDays(scoreFrom))
                                .scoringEnd(today.plusDays(scoreTo))
                                .build());
        return round;
    }

    @Test
    void withoutAFacultyScheduleTheRoundScheduleApplies() {
        InnovationRound round = round();
        assertFalse(InnovationSchedule.canSubmit(round, "d1", today));
        assertTrue(InnovationSchedule.canScore(round, ReviewCouncilLevelEnum.KHOA, "d1", today));
    }

    @Test
    void extendedFacultySubmissionStaysOpenWhileTheFacultyIsScoring() {
        InnovationRound round = withFaculty(-10, 1, -2, 3);
        assertTrue(
                InnovationSchedule.canSubmit(round, "d1", today), "khoa gia hạn nộp: nộp trễ được");
        assertFalse(
                InnovationSchedule.canSubmit(round, "d2", today),
                "khoa khác theo lịch đợt: đã hết hạn nộp");
        assertTrue(InnovationSchedule.canScore(round, ReviewCouncilLevelEnum.KHOA, "d1", today));
        assertFalse(
                InnovationSchedule.canSubmit(round, "d1", today.plusDays(2)),
                "qua hạn nộp đã gia hạn thì đóng");
    }

    @Test
    void facultyScoringFollowsTheFacultyWindowNotTheRoundPhase() {
        InnovationRound round = withFaculty(-10, -1, 1, 4);
        assertFalse(
                InnovationSchedule.canScore(round, ReviewCouncilLevelEnum.KHOA, "d1", today),
                "khoa chưa sang giai đoạn Chấm");
        assertTrue(
                InnovationSchedule.canScore(round, ReviewCouncilLevelEnum.KHOA, "d2", today),
                "khoa khác vẫn theo đợt");
        assertTrue(
                InnovationSchedule.canScore(
                        round, ReviewCouncilLevelEnum.KHOA, "d1", today.plusDays(1)));
        assertFalse(
                InnovationSchedule.canScore(round, ReviewCouncilLevelEnum.TRUONG, "d1", today),
                "cấp Trường không đổi");
    }

    @Test
    void facultyWindowMustStayInsideTheRoundFrame() {
        InnovationRound round = round();
        assertDoesNotThrow(
                () ->
                        InnovationSchedule.validateFacultyWindow(
                                round,
                                today.minusDays(10),
                                today,
                                today.minusDays(1),
                                today.plusDays(5)));
        AppException tooLong =
                assertThrows(
                        AppException.class,
                        () ->
                                InnovationSchedule.validateFacultyWindow(
                                        round,
                                        today.minusDays(10),
                                        today,
                                        today.minusDays(1),
                                        today.plusDays(6)));
        assertTrue(tooLong.getMessage().contains("gia hạn"));
        assertThrows(
                AppException.class,
                () ->
                        InnovationSchedule.validateFacultyWindow(
                                round, today.minusDays(11), today, today, today.plusDays(2)));
        assertThrows(
                AppException.class,
                () ->
                        InnovationSchedule.validateFacultyWindow(
                                round,
                                today.minusDays(5),
                                today.plusDays(3),
                                today,
                                today.plusDays(2)),
                "hạn nộp sau hạn chấm");
        assertThrows(
                AppException.class,
                () ->
                        InnovationSchedule.validateFacultyWindow(
                                round, today, today, today.minusDays(1), today.plusDays(2)),
                "chấm bắt đầu trước khi mở nộp");
    }

    @Test
    void facultyCouncilsAreScheduledInsideTheFacultyScoringWindow() {
        InnovationRound round = withFaculty(-10, -1, -8, -1);
        // cửa sổ Chấm của khoa [−8, −1] nằm ngoài giai đoạn Chấm Khoa của đợt [−5,
        // +5] ở đầu: vẫn hợp lệ theo khoa
        var window =
                CouncilSchedule.resolve(
                        round,
                        ReviewCouncilLevelEnum.KHOA,
                        "d1",
                        date(today.minusDays(3)),
                        date(today.minusDays(1)),
                        null,
                        null,
                        today.minusDays(2));
        assertEquals(today.minusDays(1), window.end());
        assertThrows(
                AppException.class,
                () ->
                        CouncilSchedule.resolve(
                                round,
                                ReviewCouncilLevelEnum.KHOA,
                                "d1",
                                date(today.minusDays(3)),
                                date(today.plusDays(2)),
                                null,
                                null,
                                today.minusDays(2)));
    }

    @Test
    void stageOfAFacultySchedule() {
        assertEquals(
                Stage.SUBMISSION,
                DepartmentScheduleServiceImpl.stage(
                        today.minusDays(1), today, today.plusDays(1), today.plusDays(3), today));
        assertEquals(
                Stage.SUBMISSION_AND_SCORING,
                DepartmentScheduleServiceImpl.stage(
                        today.minusDays(3), today, today.minusDays(1), today.plusDays(3), today));
        assertEquals(
                Stage.SCORING,
                DepartmentScheduleServiceImpl.stage(
                        today.minusDays(3),
                        today.minusDays(2),
                        today.minusDays(1),
                        today.plusDays(3),
                        today));
        assertEquals(
                Stage.FINISHED,
                DepartmentScheduleServiceImpl.stage(
                        today.minusDays(9),
                        today.minusDays(5),
                        today.minusDays(4),
                        today.minusDays(1),
                        today));
        assertEquals(
                Stage.NOT_STARTED,
                DepartmentScheduleServiceImpl.stage(
                        today.plusDays(1),
                        today.plusDays(2),
                        today.plusDays(3),
                        today.plusDays(4),
                        today));
    }

    @Test
    void submittingWhileTheFacultyIsScoringIsLate() {
        assertTrue(
                InnovationSchedule.isLateSubmission(withFaculty(-10, 1, -2, 3), "d1", today),
                "khoa đã sang Chấm: gia hạn nộp = nộp trễ");
        assertFalse(
                InnovationSchedule.isLateSubmission(withFaculty(-10, 1, 2, 5), "d1", today),
                "khoa còn trong Nộp: không trễ");
        assertFalse(
                InnovationSchedule.isLateSubmission(withFaculty(0, 0, 0, 3), "d1", today),
                "mở Nộp và sang Chấm cùng ngày: không trễ");
    }
}
