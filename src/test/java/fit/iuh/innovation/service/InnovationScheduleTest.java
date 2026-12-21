package fit.iuh.innovation.service;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.dto.request.innovation.InnovationPhaseRequest;
import fit.iuh.innovation.entity.InnovationPhase;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;
import fit.iuh.innovation.mapper.InnovationPhaseMapper;
import fit.iuh.innovation.service.innovation.support.InnovationSchedule;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Date;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mapstruct.factory.Mappers;

class InnovationScheduleTest {
    private Date date(String day) {
        return Date.from(Instant.parse(day + "T00:00:00Z"));
    }

    private InnovationPhaseRequest phase(
            String start,
            String end,
            int order,
            PhaseTypeEnum type,
            boolean deadline,
            boolean late) {
        return new InnovationPhaseRequest(
                "Giai đoạn " + order,
                type,
                start == null ? null : date(start),
                end == null ? null : date(end),
                "Mô tả",
                ReviewCouncilLevelEnum.KHOA,
                order,
                deadline,
                late);
    }

    private void validate(List<InnovationPhaseRequest> phases) {
        InnovationSchedule.validate(date("2026-11-01"), date("2026-11-30"), phases);
    }

    private void rejects(ErrorCode code, List<InnovationPhaseRequest> phases) {
        assertEquals(code, assertThrows(AppException.class, () -> validate(phases)).getErrorCode());
    }

    private InnovationRound round(boolean deadline, boolean late) {
        var p =
                Mappers.getMapper(InnovationPhaseMapper.class)
                        .toInnovationPhase(
                                phase(
                                        "2026-11-01",
                                        "2026-11-10",
                                        1,
                                        PhaseTypeEnum.SUBMISSION,
                                        deadline,
                                        late));
        var round = new InnovationRound();
        round.setStartDate(date("2026-11-01"));
        round.setEndDate(date("2026-11-30"));
        round.setInnovationRoundStatus(InnovationRoundStatus.ACTIVE);
        var mapper = Mappers.getMapper(InnovationPhaseMapper.class);
        round.setInnovationPhases(
                Set.of(
                        p,
                        mapper.toInnovationPhase(
                                phase(
                                        "2026-11-15",
                                        "2026-11-20",
                                        2,
                                        PhaseTypeEnum.SCORING,
                                        false,
                                        false)),
                        mapper.toInnovationPhase(
                                phase(
                                        "2026-11-21",
                                        "2026-11-30",
                                        3,
                                        PhaseTypeEnum.ANNOUNCEMENT,
                                        false,
                                        false))));
        return round;
    }

    @Test
    void acceptsSingleDayPhaseAndConsecutiveDays() {
        validate(
                List.of(
                        phase("2026-11-01", "2026-11-01", 1, PhaseTypeEnum.SUBMISSION, true, false),
                        phase("2026-11-02", "2026-11-29", 2, PhaseTypeEnum.SCORING, false, false),
                        phase(
                                "2026-11-30",
                                "2026-11-30",
                                3,
                                PhaseTypeEnum.ANNOUNCEMENT,
                                false,
                                false)));
    }

    @Test
    void rejectsMissingAndReversedRoundDates() {
        assertEquals(
                ErrorCode.ROUND_DATES_INVALID,
                assertThrows(
                                AppException.class,
                                () ->
                                        InnovationSchedule.validate(
                                                null, date("2026-11-30"), List.of()))
                        .getErrorCode());
        assertThrows(
                AppException.class,
                () ->
                        InnovationSchedule.validate(
                                date("2026-11-30"), date("2026-11-01"), List.of()));
    }

    @Test
    void rejectsMissingPhaseAndMissingSubmission() {
        rejects(ErrorCode.ROUND_PHASES_REQUIRED, List.of());
        rejects(
                ErrorCode.ROUND_PHASES_REQUIRED,
                List.of(phase("2026-11-01", "2026-11-10", 1, PhaseTypeEnum.SCORING, false, false)));
    }

    @Test
    void rejectsMissingOutOfBoundsAndReversedPhaseDates() {
        rejects(
                ErrorCode.PHASE_DATES_INVALID,
                List.of(phase(null, "2026-11-10", 1, PhaseTypeEnum.SUBMISSION, false, false)));
        rejects(
                ErrorCode.PHASE_DATES_INVALID,
                List.of(
                        phase(
                                "2026-10-31",
                                "2026-11-10",
                                1,
                                PhaseTypeEnum.SUBMISSION,
                                false,
                                false)));
        rejects(
                ErrorCode.PHASE_DATES_INVALID,
                List.of(
                        phase(
                                "2026-11-01",
                                "2026-12-01",
                                1,
                                PhaseTypeEnum.SUBMISSION,
                                false,
                                false)));
        rejects(
                ErrorCode.PHASE_DATES_INVALID,
                List.of(
                        phase(
                                "2026-11-10",
                                "2026-11-01",
                                1,
                                PhaseTypeEnum.SUBMISSION,
                                false,
                                false)));
    }

    @Test
    void rejectsOverlapIncludingSameDay() {
        rejects(
                ErrorCode.PHASE_DATES_OVERLAP,
                List.of(
                        phase(
                                "2026-11-01",
                                "2026-11-10",
                                1,
                                PhaseTypeEnum.SUBMISSION,
                                false,
                                false),
                        phase("2026-11-10", "2026-11-20", 2, PhaseTypeEnum.SCORING, false, false)));
    }

    @Test
    void rejectsInvalidOrder() {
        rejects(
                ErrorCode.PHASE_DETAILS_INVALID,
                List.of(
                        phase(
                                "2026-11-01",
                                "2026-11-10",
                                2,
                                PhaseTypeEnum.SUBMISSION,
                                false,
                                false)));
    }

    @Test
    void rejectsDuplicateDeadlines() {
        rejects(
                ErrorCode.PHASE_DEADLINE_INVALID,
                List.of(
                        phase("2026-11-01", "2026-11-10", 1, PhaseTypeEnum.SUBMISSION, true, false),
                        phase(
                                "2026-11-11",
                                "2026-11-20",
                                2,
                                PhaseTypeEnum.SUBMISSION,
                                true,
                                false)));
    }

    @Test
    void rejectsSubmissionOptionsOnScoring() {
        rejects(
                ErrorCode.PHASE_DEADLINE_INVALID,
                List.of(
                        phase(
                                "2026-11-01",
                                "2026-11-10",
                                1,
                                PhaseTypeEnum.SUBMISSION,
                                false,
                                false),
                        phase("2026-11-11", "2026-11-20", 2, PhaseTypeEnum.SCORING, false, true)));
    }

    @Test
    void mapperPersistsDeadlineAndRoundTripsResponse() {
        var mapper = Mappers.getMapper(InnovationPhaseMapper.class);
        var entity =
                round(true, false).getInnovationPhases().stream()
                        .filter(p -> p.getPhaseType() == PhaseTypeEnum.SUBMISSION)
                        .findFirst()
                        .orElseThrow();
        assertTrue(entity.isDeadline());
        assertTrue(mapper.toResponse(entity).deadline());
        assertTrue(mapper.toResponse(entity).isDeadline());
    }

    @Test
    void acceptsFrontendDateAndDeadlineJsonContract() {
        var mapper = tools.jackson.databind.json.JsonMapper.builder().build();
        var request =
                mapper.readValue(
                        """
                {"name":"Nộp hồ sơ","phaseTypeEnum":"SUBMISSION","phaseOrer":1,
                 "startDate":"2026-11-01","endDate":"2026-11-10",
                 "isDeadline":true,"allowLateSubmission":false}
                """,
                        InnovationPhaseRequest.class);
        assertTrue(request.isDeadline());
        assertEquals(LocalDate.parse("2026-11-10"), InnovationSchedule.day(request.endDate()));
    }

    @Test
    void submissionIncludesStartAndEndDayButRejectsNextDay() {
        var round = round(true, false);
        InnovationSchedule.requireSubmission(round, LocalDate.parse("2026-11-01"));
        InnovationSchedule.requireSubmission(round, LocalDate.parse("2026-11-10"));
        assertThrows(
                AppException.class,
                () -> InnovationSchedule.requireSubmission(round, LocalDate.parse("2026-11-11")));
        assertThrows(
                AppException.class,
                () -> InnovationSchedule.requireSubmission(round, LocalDate.parse("2026-10-31")));
    }

    @Test
    void lateSubmissionStopsAtScoringAndNeverExceedsRoundEnd() {
        var round = round(false, true);
        InnovationSchedule.requireSubmission(round, LocalDate.parse("2026-11-14"));
        assertThrows(
                AppException.class,
                () -> InnovationSchedule.requireSubmission(round, LocalDate.parse("2026-11-15")));
        assertThrows(
                AppException.class,
                () -> InnovationSchedule.requireSubmission(round, LocalDate.parse("2026-12-01")));
    }

    @Test
    void hardDeadlineOverridesLateFlagOnLegacyData() {
        assertThrows(
                AppException.class,
                () ->
                        InnovationSchedule.requireSubmission(
                                round(true, true), LocalDate.parse("2026-11-11")));
    }

    @Test
    void draftAndClosedRoundsNeverAcceptSubmissions() {
        for (var status :
                List.of(
                        InnovationRoundStatus.DRAFT,
                        InnovationRoundStatus.DISABLED,
                        InnovationRoundStatus.COMPLETE)) {
            var round = round(false, true);
            round.setInnovationRoundStatus(status);
            assertThrows(
                    AppException.class,
                    () ->
                            InnovationSchedule.requireSubmission(
                                    round, LocalDate.parse("2026-11-05")));
        }
    }

    @Test
    void laterSubmissionPhaseDoesNotInheritEarlierLateFlag() {
        var round = round(false, true);
        InnovationPhase later = new InnovationPhase();
        later.setPhaseType(PhaseTypeEnum.SUBMISSION);
        later.setName("Second submission");
        later.setPhaseOrder(2);
        later.setStartDate(date("2026-11-15"));
        later.setEndDate(date("2026-11-20"));
        var mapper = Mappers.getMapper(InnovationPhaseMapper.class);
        round.setInnovationPhases(
                Set.of(
                        round.getInnovationPhases().stream()
                                .filter(p -> p.getPhaseType() == PhaseTypeEnum.SUBMISSION)
                                .findFirst()
                                .orElseThrow(),
                        later,
                        mapper.toInnovationPhase(
                                phase(
                                        "2026-11-23",
                                        "2026-11-25",
                                        3,
                                        PhaseTypeEnum.SCORING,
                                        false,
                                        false)),
                        mapper.toInnovationPhase(
                                phase(
                                        "2026-11-26",
                                        "2026-11-30",
                                        4,
                                        PhaseTypeEnum.ANNOUNCEMENT,
                                        false,
                                        false))));
        InnovationSchedule.requireSubmission(round, LocalDate.parse("2026-11-15"));
        assertThrows(
                AppException.class,
                () -> InnovationSchedule.requireSubmission(round, LocalDate.parse("2026-11-21")));
    }

    @Test
    void lateSubmissionCannotCarryIntoScoringOrAnnouncement() {
        var round = round(false, true);
        assertTrue(InnovationSchedule.canSubmit(round, LocalDate.parse("2026-11-14")));
        assertFalse(InnovationSchedule.canSubmit(round, LocalDate.parse("2026-11-15")));
        assertFalse(InnovationSchedule.canSubmit(round, LocalDate.parse("2026-11-21")));
    }

    @Test
    void scoringIsLimitedToDatesAndCouncilLevel() {
        var round = round(false, false);
        var scoring =
                round.getInnovationPhases().stream()
                        .filter(p -> p.getPhaseType() == PhaseTypeEnum.SCORING)
                        .findFirst()
                        .orElseThrow();
        scoring.setStartDate(date("2026-11-11"));
        assertFalse(
                InnovationSchedule.canScore(
                        round, ReviewCouncilLevelEnum.KHOA, LocalDate.parse("2026-11-10")));
        assertTrue(
                InnovationSchedule.canScore(
                        round, ReviewCouncilLevelEnum.KHOA, LocalDate.parse("2026-11-11")));
        assertTrue(
                InnovationSchedule.canScore(
                        round, ReviewCouncilLevelEnum.KHOA, LocalDate.parse("2026-11-20")));
        assertFalse(
                InnovationSchedule.canScore(
                        round, ReviewCouncilLevelEnum.KHOA, LocalDate.parse("2026-11-21")));
        assertFalse(
                InnovationSchedule.canScore(
                        round, ReviewCouncilLevelEnum.TRUONG, LocalDate.parse("2026-11-15")));
    }

    @Test
    void malformedLegacySchedulesNeverAllowScoring() {
        var round = round(false, false);
        round.setInnovationPhases(
                Set.of(
                        InnovationPhase.builder()
                                .phaseType(PhaseTypeEnum.SCORING)
                                .reviewCouncilLevel(ReviewCouncilLevelEnum.KHOA)
                                .startDate(date("2026-11-11"))
                                .endDate(date("2026-11-30"))
                                .build(),
                        InnovationPhase.builder()
                                .phaseType(PhaseTypeEnum.ANNOUNCEMENT)
                                .startDate(date("2026-11-21"))
                                .endDate(date("2026-11-25"))
                                .build()));
        assertFalse(
                InnovationSchedule.canScore(
                        round, ReviewCouncilLevelEnum.KHOA, LocalDate.parse("2026-11-20")));
        assertFalse(
                InnovationSchedule.canScore(
                        round, ReviewCouncilLevelEnum.KHOA, LocalDate.parse("2026-11-21")));
        assertFalse(
                InnovationSchedule.canScore(
                        round, ReviewCouncilLevelEnum.KHOA, LocalDate.parse("2026-11-26")));
    }

    @Test
    void scheduleCannotReopenSubmissionAfterScoring() {
        rejects(
                ErrorCode.PHASE_SEQUENCE_INVALID,
                List.of(
                        phase(
                                "2026-11-01",
                                "2026-11-05",
                                1,
                                PhaseTypeEnum.SUBMISSION,
                                false,
                                false),
                        phase("2026-11-06", "2026-11-10", 2, PhaseTypeEnum.SCORING, false, false),
                        phase(
                                "2026-11-11",
                                "2026-11-20",
                                3,
                                PhaseTypeEnum.SUBMISSION,
                                false,
                                false)));
    }

    @ParameterizedTest
    @EnumSource(PhaseTypeEnum.class)
    void missingAnyRequiredPhaseRejectsBothConfigurationAndRuntimeOperations(
            PhaseTypeEnum missing) {
        var mapper = Mappers.getMapper(InnovationPhaseMapper.class);
        var phases =
                List.of(
                        phase(
                                "2026-11-01",
                                "2026-11-10",
                                1,
                                PhaseTypeEnum.SUBMISSION,
                                false,
                                false),
                        phase("2026-11-15", "2026-11-20", 2, PhaseTypeEnum.SCORING, false, false),
                        phase(
                                "2026-11-21",
                                "2026-11-30",
                                3,
                                PhaseTypeEnum.ANNOUNCEMENT,
                                false,
                                false));
        var filtered = new java.util.ArrayList<InnovationPhaseRequest>();
        for (var p : phases)
            if (p.phaseTypeEnum() != missing)
                filtered.add(
                        new InnovationPhaseRequest(
                                p.name(),
                                p.phaseTypeEnum(),
                                p.startDate(),
                                p.endDate(),
                                p.description(),
                                p.reviewCouncilLevel(),
                                filtered.size() + 1,
                                false,
                                false));
        rejects(ErrorCode.ROUND_PHASES_REQUIRED, filtered);
        var round = round(false, false);
        round.setInnovationPhases(new java.util.HashSet<>(mapper.toInnovationPhase(filtered)));
        assertFalse(InnovationSchedule.canSubmit(round, LocalDate.parse("2026-11-05")));
        assertFalse(
                InnovationSchedule.canScore(
                        round, ReviewCouncilLevelEnum.KHOA, LocalDate.parse("2026-11-16")));
    }

    @Test
    void publicationRequiresAnActiveRoundAndInclusiveAnnouncementDates() {
        var round = round(false, false);
        assertFalse(InnovationSchedule.canPublish(round, LocalDate.parse("2026-11-20")));
        assertTrue(InnovationSchedule.canPublish(round, LocalDate.parse("2026-11-21")));
        assertTrue(InnovationSchedule.canPublish(round, LocalDate.parse("2026-11-30")));
        assertFalse(InnovationSchedule.canPublish(round, LocalDate.parse("2026-12-01")));
        round.setInnovationRoundStatus(InnovationRoundStatus.DISABLED);
        assertFalse(InnovationSchedule.canPublish(round, LocalDate.parse("2026-11-25")));
    }

    @Test
    void rejectsSchoolScoringBeforeFacultyScoring() {
        rejects(
                ErrorCode.PHASE_SEQUENCE_INVALID,
                List.of(
                        phase("2026-11-01", "2026-11-10", 1, PhaseTypeEnum.SUBMISSION, true, false),
                        new InnovationPhaseRequest(
                                "School",
                                PhaseTypeEnum.SCORING,
                                date("2026-11-11"),
                                date("2026-11-15"),
                                "",
                                ReviewCouncilLevelEnum.TRUONG,
                                2,
                                false,
                                false),
                        phase("2026-11-16", "2026-11-20", 3, PhaseTypeEnum.SCORING, false, false),
                        phase(
                                "2026-11-21",
                                "2026-11-30",
                                4,
                                PhaseTypeEnum.ANNOUNCEMENT,
                                false,
                                false)));
    }

    @Test
    void allowsSeparateKhoaAndTruongScoringPhases() {
        validate(
                List.of(
                        phase("2026-11-01", "2026-11-10", 1, PhaseTypeEnum.SUBMISSION, true, false),
                        phase("2026-11-11", "2026-11-15", 2, PhaseTypeEnum.SCORING, false, false),
                        new InnovationPhaseRequest(
                                "Chấm Trường",
                                PhaseTypeEnum.SCORING,
                                date("2026-11-16"),
                                date("2026-11-20"),
                                "",
                                ReviewCouncilLevelEnum.TRUONG,
                                3,
                                false,
                                false),
                        phase(
                                "2026-11-21",
                                "2026-11-30",
                                4,
                                PhaseTypeEnum.ANNOUNCEMENT,
                                false,
                                false)));
    }

    // ── Nộp trễ có ngày "Nộp trễ đến" (2026-12-15) ─────────────────────────
    private InnovationPhaseRequest submission(boolean deadline, String lateUntil) {
        return new InnovationPhaseRequest(
                "Nộp hồ sơ",
                PhaseTypeEnum.SUBMISSION,
                date("2026-11-01"),
                date("2026-11-10"),
                "Mô tả",
                null,
                1,
                deadline,
                lateUntil != null,
                lateUntil == null ? null : date(lateUntil));
    }

    private InnovationPhaseRequest scoring(
            String start, String end, int order, ReviewCouncilLevelEnum level) {
        return new InnovationPhaseRequest(
                "Chấm " + level,
                PhaseTypeEnum.SCORING,
                date(start),
                date(end),
                "Mô tả",
                level,
                order,
                false,
                false);
    }

    private List<InnovationPhaseRequest> lateSchedule(boolean deadline, String lateUntil) {
        return List.of(
                submission(deadline, lateUntil),
                scoring("2026-11-11", "2026-11-18", 2, ReviewCouncilLevelEnum.KHOA),
                scoring("2026-11-19", "2026-11-24", 3, ReviewCouncilLevelEnum.TRUONG),
                phase("2026-11-25", "2026-11-30", 4, PhaseTypeEnum.ANNOUNCEMENT, false, false));
    }

    private InnovationRound lateRound(boolean deadline, String lateUntil) {
        var mapper = Mappers.getMapper(InnovationPhaseMapper.class);
        var round = new InnovationRound();
        round.setStartDate(date("2026-11-01"));
        round.setEndDate(date("2026-11-30"));
        round.setInnovationRoundStatus(InnovationRoundStatus.ACTIVE);
        round.setInnovationPhases(
                new java.util.HashSet<>(
                        mapper.toInnovationPhase(lateSchedule(deadline, lateUntil))));
        return round;
    }

    @Test
    void lateUntilMayOverlapFacultyScoringButNotSchoolScoring() {
        validate(lateSchedule(false, "2026-11-15"));
        validate(lateSchedule(true, "2026-11-18")); // hạn chót + nộp trễ cùng lúc
        rejects(ErrorCode.PHASE_DEADLINE_INVALID, lateSchedule(false, "2026-11-19"));
        rejects(ErrorCode.PHASE_DEADLINE_INVALID, lateSchedule(false, "2026-11-10"));
    }

    @Test
    void enablingLateRequiresADateOnlyWhenEditing() {
        var legacy =
                new InnovationPhaseRequest(
                        "Nộp",
                        PhaseTypeEnum.SUBMISSION,
                        date("2026-11-01"),
                        date("2026-11-10"),
                        "",
                        null,
                        1,
                        false,
                        true);
        assertThrows(
                AppException.class, () -> InnovationSchedule.requireLateDates(List.of(legacy)));
        InnovationSchedule.requireLateDates(lateSchedule(false, "2026-11-15"));
    }

    @Test
    void lateWindowRunsIntoFacultyScoringUntilTheLateDate() {
        var round = lateRound(false, "2026-11-15");
        assertTrue(InnovationSchedule.canSubmit(round, LocalDate.parse("2026-11-10")));
        assertTrue(InnovationSchedule.canSubmit(round, LocalDate.parse("2026-11-13")));
        assertTrue(InnovationSchedule.canSubmit(round, LocalDate.parse("2026-11-15")));
        assertFalse(InnovationSchedule.canSubmit(round, LocalDate.parse("2026-11-16")));
        assertFalse(
                InnovationSchedule.isLateSubmission(round, null, LocalDate.parse("2026-11-10")));
        assertTrue(InnovationSchedule.isLateSubmission(round, null, LocalDate.parse("2026-11-13")));
    }

    @Test
    void deadlineWithLateIsAHardStopAtTheLateDate() {
        var round = lateRound(true, "2026-11-12");
        assertTrue(InnovationSchedule.canSubmit(round, LocalDate.parse("2026-11-12")));
        assertFalse(InnovationSchedule.canSubmit(round, LocalDate.parse("2026-11-13")));
    }

    @Test
    void noLateMeansSubmissionEndsWithThePhase() {
        var round = lateRound(false, null);
        assertTrue(InnovationSchedule.canSubmit(round, LocalDate.parse("2026-11-10")));
        assertFalse(InnovationSchedule.canSubmit(round, LocalDate.parse("2026-11-11")));
    }
}
