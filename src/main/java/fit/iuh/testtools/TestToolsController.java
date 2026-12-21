package fit.iuh.testtools;

import fit.iuh.innovation.entity.Council;
import fit.iuh.innovation.entity.InnovationPhase;
import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.repository.council.CouncilRepository;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.innovation.service.innovation.InnovationRoundLifecycleService;
import fit.iuh.innovation.service.innovation.InnovationRoundService;
import fit.iuh.innovation.service.innovation.InnovationSchedule;
import fit.iuh.shared.dto.response.ApiResponse;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;

/**
 * TEMPORARY TEST TOOL — "jump to phase" for innovation rounds, so each phase can be tested without
 * waiting for its date.
 *
 * <p>It moves the whole schedule of a round (round, phases, councils) by the same number of days so
 * the chosen phase starts today, then runs the daily lifecycle job (auto-publication, completion)
 * exactly as production would. Nothing else in the app depends on this package.
 *
 * <p>Enabled only with {@code app.test-tools.enabled=true} (APP_TEST_TOOLS_ENABLED=true in .env)
 * and only for system admins. To remove: delete this package, the folder
 * KLTN-FE/src/features/testTools, the {@code <RoundPhaseJumpPanel/>} line in RoundOverviewTab.tsx
 * and APP_TEST_TOOLS_ENABLED from .env and application.yaml.
 */
@RestController
@RequestMapping("/api/test-tools")
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.test-tools.enabled", havingValue = "true")
@PreAuthorize("hasAnyRole('ADMIN')")
public class TestToolsController {
    private static final long DAY = 24L * 3600 * 1000;
    private final InnovationRoundRepository rounds;
    private final CouncilRepository councils;
    private final InnovationRoundService roundService;
    private final InnovationRoundLifecycleService lifecycle;
    private final TransactionTemplate tx;

    /** Lets the UI show the panel only when the tools are switched on. */
    @GetMapping("/status")
    public ApiResponse<Map<String, Boolean>> status() {
        return ApiResponse.<Map<String, Boolean>>builder().result(Map.of("enabled", true)).build();
    }

    @PostMapping("/innovation-rounds/{roundId}/jump")
    @CacheEvict(
            value = {
                "innovation-rounds",
                "innovation-round",
                "councils",
                "innovations",
                "innovation"
            },
            allEntries = true)
    public ApiResponse<Object> jumpToPhase(
            @PathVariable String roundId, @RequestParam int phaseOrder) {
        // Each step commits on its own (like the real scheduler): the date shift is saved even if a
        // later step fails,
        // and the daily job never runs inside the shift's persistence context.
        long[] days = new long[1];
        boolean draft =
                Boolean.TRUE.equals(
                        tx.execute(
                                status -> {
                                    InnovationRound round =
                                            rounds.findById(roundId)
                                                    .orElseThrow(
                                                            () ->
                                                                    new AppException(
                                                                            ErrorCode
                                                                                    .INNOVATION_ROUND_NOT_FOUND));
                                    boolean isDraft =
                                            round.getInnovationRoundStatus()
                                                    == InnovationRoundStatus.DRAFT;
                                    if (!isDraft
                                            && round.getInnovationRoundStatus()
                                                    != InnovationRoundStatus.ACTIVE)
                                        throw new AppException(
                                                ErrorCode.INVALID_REQUEST,
                                                "Chỉ nhảy giai đoạn được với đợt nháp hoặc đang hoạt động.");
                                    InnovationPhase target =
                                            round.getInnovationPhases().stream()
                                                    .filter(
                                                            p ->
                                                                    p.getPhaseOrder() != null
                                                                            && p.getPhaseOrder()
                                                                                    == phaseOrder)
                                                    .findFirst()
                                                    .orElseThrow(
                                                            () ->
                                                                    new AppException(
                                                                            ErrorCode
                                                                                    .INVALID_REQUEST,
                                                                            "Không có giai đoạn "
                                                                                    + phaseOrder
                                                                                    + "."));

                                    // days to move back so the target phase starts today
                                    // (negative = move forward, i.e. reopen an earlier phase)
                                    days[0] =
                                            ChronoUnit.DAYS.between(
                                                    InnovationSchedule.today(),
                                                    InnovationSchedule.day(target.getStartDate()));
                                    round.setStartDate(shift(round.getStartDate(), days[0]));
                                    round.setEndDate(shift(round.getEndDate(), days[0]));
                                    shiftPhasesAndFacultySchedules(round, days[0]);
                                    for (Council c : councils.findByInnovationRound_Id(roundId)) {
                                        c.setStartDate(shift(c.getStartDate(), days[0]));
                                        c.setEndDate(shift(c.getEndDate(), days[0]));
                                        c.setFinishAt(shift(c.getFinishAt(), days[0]));
                                    }
                                    rounds.save(round);
                                    return isDraft;
                                }));
        // đợt nháp: kích hoạt trước ngày như bấm "Kích hoạt"
        // (kiểm tra lịch + bắt buộc Mẫu 1/2, kích hoạt mẫu của đợt)
        if (draft) roundService.activateInnovationRound(roundId);
        lifecycle.runDaily(); // e.g. reaching the announcement phase publishes school-approved
        // innovations
        return ApiResponse.<Object>builder()
                .message(
                        "Đã chuyển tới giai đoạn "
                                + phaseOrder
                                + " (lịch dời "
                                + days[0]
                                + " ngày).")
                .result(roundService.getOperationWindow(roundId))
                .build();
    }

    /**
     * "Kết thúc đợt": dời toàn bộ lịch để ngày kết thúc đợt là hôm qua, rồi chạy job hằng ngày như
     * production (chốt phiếu + đóng hội đồng Trường, công bố sáng kiến đạt, đợt chuyển "Đã kết
     * thúc").
     */
    @PostMapping("/innovation-rounds/{roundId}/finish")
    @CacheEvict(
            value = {
                "innovation-rounds",
                "innovation-round",
                "councils",
                "innovations",
                "innovation"
            },
            allEntries = true)
    public ApiResponse<Object> finishRound(@PathVariable String roundId) {
        long[] days = new long[1];
        tx.executeWithoutResult(
                status -> {
                    InnovationRound round =
                            rounds.findById(roundId)
                                    .orElseThrow(
                                            () ->
                                                    new AppException(
                                                            ErrorCode.INNOVATION_ROUND_NOT_FOUND));
                    if (round.getInnovationRoundStatus() != InnovationRoundStatus.ACTIVE)
                        throw new AppException(
                                ErrorCode.INVALID_REQUEST, "Chỉ kết thúc được đợt đang hoạt động.");
                    if (round.getEndDate() == null)
                        throw new AppException(
                                ErrorCode.INVALID_REQUEST, "Đợt chưa có ngày kết thúc.");
                    days[0] =
                            ChronoUnit.DAYS.between(
                                    InnovationSchedule.today().minusDays(1),
                                    InnovationSchedule.day(round.getEndDate()));
                    round.setStartDate(shift(round.getStartDate(), days[0]));
                    round.setEndDate(shift(round.getEndDate(), days[0]));
                    shiftPhasesAndFacultySchedules(round, days[0]);
                    for (Council c : councils.findByInnovationRound_Id(roundId)) {
                        c.setStartDate(shift(c.getStartDate(), days[0]));
                        c.setEndDate(shift(c.getEndDate(), days[0]));
                        c.setFinishAt(shift(c.getFinishAt(), days[0]));
                    }
                    rounds.save(round);
                });
        lifecycle.runDaily();
        return ApiResponse.<Object>builder()
                .message("Đã kết thúc đợt (lịch dời " + days[0] + " ngày).")
                .result(roundService.getOperationWindow(roundId))
                .build();
    }

    /** Giai đoạn (kể cả ngày "Nộp trễ đến") và lịch riêng của các khoa dời cùng số ngày với đợt. */
    private static void shiftPhasesAndFacultySchedules(InnovationRound round, long days) {
        for (InnovationPhase p : round.getInnovationPhases()) {
            p.setStartDate(shift(p.getStartDate(), days));
            p.setEndDate(shift(p.getEndDate(), days));
            p.setLateSubmissionUntil(shift(p.getLateSubmissionUntil(), days));
        }
        if (round.getDepartmentSchedules() != null)
            round.getDepartmentSchedules()
                    .forEach(
                            s -> {
                                s.setSubmissionStart(shiftDay(s.getSubmissionStart(), days));
                                s.setSubmissionEnd(shiftDay(s.getSubmissionEnd(), days));
                                s.setScoringStart(shiftDay(s.getScoringStart(), days));
                                s.setScoringEnd(shiftDay(s.getScoringEnd(), days));
                            });
    }

    private static java.time.LocalDate shiftDay(java.time.LocalDate day, long days) {
        return day == null ? null : day.minusDays(days);
    }

    private static Date shift(Date date, long days) {
        return date == null ? null : new Date(date.getTime() - days * DAY);
    }
}
