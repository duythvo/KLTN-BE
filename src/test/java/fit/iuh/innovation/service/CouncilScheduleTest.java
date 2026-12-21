package fit.iuh.innovation.service;

import static fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.KHOA;
import static fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum.TRUONG;
import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.dto.request.innovation.InnovationPhaseRequest;
import fit.iuh.innovation.entity.Council;
import fit.iuh.innovation.entity.InnovationPhase;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.service.council.support.CouncilSchedule;
import fit.iuh.innovation.service.council.support.CouncilSchedule.Window;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Bất biến: phase.start <= council.start <= council.end <= phase.end (ngày lịch, bao gồm 2 đầu).
 */
class CouncilScheduleTest {

    private static final LocalDate TODAY = LocalDate.parse("2026-11-07");

    private static Date d(String day) {
        return Date.from(Instant.parse(day + "T00:00:00Z"));
    }

    /** Đợt: chấm Khoa 10/11–20/11, chấm Trường 25/11–30/11. */
    private static InnovationRound round() {
        InnovationRound r = new InnovationRound();
        r.setInnovationPhases(
                new HashSet<>(
                        Set.of(
                                phase(KHOA, "2026-11-10", "2026-11-20"),
                                phase(TRUONG, "2026-11-25", "2026-11-30"),
                                InnovationPhase.builder()
                                        .phaseType(PhaseTypeEnum.SUBMISSION)
                                        .startDate(d("2026-11-01"))
                                        .endDate(d("2026-11-09"))
                                        .build())));
        return r;
    }

    private static InnovationPhase phase(ReviewCouncilLevelEnum level, String from, String to) {
        return InnovationPhase.builder()
                .phaseType(PhaseTypeEnum.SCORING)
                .reviewCouncilLevel(level)
                .startDate(d(from))
                .endDate(d(to))
                .build();
    }

    private static ErrorCode errorOf(Runnable r) {
        return assertThrows(AppException.class, r::run).getErrorCode();
    }

    @Test
    void acceptsExactPhaseBoundaries() {
        Window w =
                CouncilSchedule.resolve(
                        round(), KHOA, d("2026-11-10"), d("2026-11-20"), null, null, TODAY);
        assertEquals(LocalDate.parse("2026-11-10"), w.start());
        assertEquals(LocalDate.parse("2026-11-20"), w.end());
    }

    @Test
    void acceptsSingleDayCouncil() {
        Window w =
                CouncilSchedule.resolve(
                        round(), KHOA, d("2026-11-15"), d("2026-11-15"), null, null, TODAY);
        assertEquals(w.start(), w.end());
    }

    @Test
    void rejectsEndBeforeStart() {
        assertEquals(
                ErrorCode.COUNCIL_SCHEDULE_INVALID,
                errorOf(
                        () ->
                                CouncilSchedule.resolve(
                                        round(),
                                        KHOA,
                                        d("2026-11-15"),
                                        d("2026-11-12"),
                                        null,
                                        null,
                                        TODAY)));
    }

    @Test
    void rejectsOneDayOutsideEitherBoundary() {
        assertEquals(
                ErrorCode.COUNCIL_SCHEDULE_OUT_OF_PHASE,
                errorOf(
                        () ->
                                CouncilSchedule.resolve(
                                        round(),
                                        KHOA,
                                        d("2026-11-09"),
                                        d("2026-11-15"),
                                        null,
                                        null,
                                        TODAY)));
        assertEquals(
                ErrorCode.COUNCIL_SCHEDULE_OUT_OF_PHASE,
                errorOf(
                        () ->
                                CouncilSchedule.resolve(
                                        round(),
                                        KHOA,
                                        d("2026-11-12"),
                                        d("2026-11-21"),
                                        null,
                                        null,
                                        TODAY)));
    }

    @Test
    void usesPhaseOfMatchingLevelOnly() {
        // khoảng hợp lệ của cấp Trường nhưng hội đồng là cấp Khoa
        assertEquals(
                ErrorCode.COUNCIL_SCHEDULE_OUT_OF_PHASE,
                errorOf(
                        () ->
                                CouncilSchedule.resolve(
                                        round(),
                                        KHOA,
                                        d("2026-11-26"),
                                        d("2026-11-28"),
                                        null,
                                        null,
                                        TODAY)));
        assertNotNull(
                CouncilSchedule.resolve(
                        round(), TRUONG, d("2026-11-26"), d("2026-11-28"), null, null, TODAY));
    }

    @Test
    void rejectsWhenRoundHasNoScoringPhaseForLevel() {
        InnovationRound r = round();
        r.getInnovationPhases().removeIf(p -> p.getReviewCouncilLevel() == TRUONG);
        assertEquals(
                ErrorCode.COUNCIL_SCORING_PHASE_NOT_FOUND,
                errorOf(() -> CouncilSchedule.resolve(r, TRUONG, null, null, null, null, TODAY)));
        assertEquals(
                ErrorCode.COUNCIL_SCORING_PHASE_NOT_FOUND,
                errorOf(() -> CouncilSchedule.resolve(null, KHOA, null, null, null, null, TODAY)));
    }

    @Test
    void rejectsScheduleThatAlreadyEnded() {
        assertEquals(
                ErrorCode.COUNCIL_FINISH_AT_INVALID,
                errorOf(
                        () ->
                                CouncilSchedule.resolve(
                                        round(),
                                        KHOA,
                                        d("2026-11-10"),
                                        d("2026-11-12"),
                                        null,
                                        null,
                                        LocalDate.parse("2026-11-13"))));
    }

    @Test
    void defaultsMissingEndsFromPhase_andLegacyFinishAtActsAsEnd() {
        Window all = CouncilSchedule.resolve(round(), KHOA, null, null, null, null, TODAY);
        assertEquals(new Window(LocalDate.parse("2026-11-10"), LocalDate.parse("2026-11-20")), all);

        // client cũ chỉ gửi finishAt = cuối ngày 18/11
        Window legacy =
                CouncilSchedule.resolve(
                        round(),
                        KHOA,
                        null,
                        null,
                        Date.from(Instant.parse("2026-11-18T23:59:59.999Z")),
                        null,
                        TODAY);
        assertEquals(
                new Window(LocalDate.parse("2026-11-10"), LocalDate.parse("2026-11-18")), legacy);
    }

    @Test
    void updateKeepsUnsentEnd() {
        Window current = new Window(LocalDate.parse("2026-11-12"), LocalDate.parse("2026-11-15"));
        Window moved =
                CouncilSchedule.resolve(round(), KHOA, null, d("2026-11-19"), null, current, TODAY);
        assertEquals(
                new Window(LocalDate.parse("2026-11-12"), LocalDate.parse("2026-11-19")), moved);
    }

    @Test
    void finishAtIsLastMillisecondOfEndDay() {
        Window w = new Window(LocalDate.parse("2026-11-12"), LocalDate.parse("2026-11-15"));
        assertEquals(Instant.parse("2026-11-15T23:59:59.999Z"), w.finishAt().toInstant());
    }

    // ── Đợt sáng kiến gia hạn / rút ngắn giai đoạn chấm ───────────────────────

    private static InnovationPhaseRequest scoringReq(
            ReviewCouncilLevelEnum level, String from, String to) {
        return new InnovationPhaseRequest(
                "Chấm", PhaseTypeEnum.SCORING, d(from), d(to), null, level, 2, false, false);
    }

    @Test
    void extendingPhaseKeepsCouncilValid_shrinkingBelowCouncilDoesNot() {
        Window council = new Window(LocalDate.parse("2026-11-12"), LocalDate.parse("2026-11-18"));

        assertTrue(
                CouncilSchedule.fitsPhaseRequests(
                        List.of(scoringReq(KHOA, "2026-11-05", "2026-11-30")), KHOA, council));
        assertTrue(
                CouncilSchedule.fitsPhaseRequests(
                        List.of(scoringReq(KHOA, "2026-11-12", "2026-11-18")), KHOA, council));
        assertFalse(
                CouncilSchedule.fitsPhaseRequests(
                        List.of(scoringReq(KHOA, "2026-11-10", "2026-11-17")), KHOA, council));
        assertFalse(
                CouncilSchedule.fitsPhaseRequests(
                        List.of(scoringReq(TRUONG, "2026-11-01", "2026-11-30")), KHOA, council));
        assertFalse(
                CouncilSchedule.fitsPhaseRequests(List.of(), KHOA, council),
                "xóa hẳn giai đoạn chấm cũng là xung đột");
    }

    @Test
    void legacyCouncilWithoutScheduleIsNeverBlocked() {
        assertTrue(CouncilSchedule.fitsPhaseRequests(List.of(), KHOA, null));
        assertTrue(CouncilSchedule.isWorkingDay(new Council(), TODAY));
    }

    @Test
    void workingDayIsInclusive() {
        Council c = new Council();
        c.setStartDate(d("2026-11-10"));
        c.setEndDate(d("2026-11-12"));
        assertFalse(CouncilSchedule.isWorkingDay(c, LocalDate.parse("2026-11-09")));
        assertTrue(CouncilSchedule.isWorkingDay(c, LocalDate.parse("2026-11-10")));
        assertTrue(CouncilSchedule.isWorkingDay(c, LocalDate.parse("2026-11-12")));
        assertFalse(CouncilSchedule.isWorkingDay(c, LocalDate.parse("2026-11-13")));
        assertEquals(
                ErrorCode.COUNCIL_OUTSIDE_WORKING_SCHEDULE,
                errorOf(() -> CouncilSchedule.requireWorkingDay(c, LocalDate.parse("2026-11-13"))));
    }
}
