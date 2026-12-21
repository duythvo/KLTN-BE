package fit.iuh.innovation.service.innovation.impl;

import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.innovation.service.innovation.InnovationRoundLifecycleService;
import fit.iuh.innovation.service.innovation.support.InnovationSchedule;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Việc hằng ngày của đợt:
 *
 * <ul>
 *   <li>biểu quyết cấp Trường: khi giai đoạn Công bố bắt đầu (hoặc đợt kết thúc), chốt các hội đồng
 *       Trường còn treo. Công nhận (FINAL_APPROVED) không còn tự động: QLKH ban hành quyết định
 *       công nhận ({@link RecognitionDecisionService});
 *   <li>kết thúc: đợt đang hoạt động đã qua ngày kết thúc chuyển sang Hoàn tất.
 * </ul>
 *
 * Cả hai idempotent, nên chạy lúc khởi động bù được những ngày server tắt.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class InnovationRoundLifecycleServiceImpl implements InnovationRoundLifecycleService {
    private final InnovationRoundRepository rounds;
    private final InnovationRepository innovations;
    private final fit.iuh.innovation.service.council.CouncilService councils;
    private final fit.iuh.innovation.repository.council.CouncilRepository councilRepository;
    private final fit.iuh.notification.service.NotificationService notifications;

    @Transactional
    @CacheEvict(
            value = {
                "innovations",
                "innovation",
                "innovation-rounds",
                "innovation-round",
                "councils"
            },
            allEntries = true)
    /** Chạy việc hằng ngày cho mọi đợt (xem mô tả lớp). */
    public void runDaily() {
        LocalDate today = InnovationSchedule.today();
        int completed = 0;
        int reminded = councils.remindMissingScores(today);
        if (reminded > 0) log.info("Sent {} scoring reminders", reminded);
        int placed = councils.placeWaitingInnovations(today);
        if (placed > 0) log.info("Placed {} late submissions into open faculty councils", placed);
        int settled = councils.concludeExpiredKhoaCouncils(today);
        if (settled > 0)
            log.info("Settled {} innovations of faculty councils past their deadline", settled);
        for (InnovationRound round : rounds.findAll()) {
            boolean ended =
                    round.getEndDate() != null
                            && today.isAfter(InnovationSchedule.day(round.getEndDate()))
                            && (round.getInnovationRoundStatus() == InnovationRoundStatus.ACTIVE
                                    || round.getInnovationRoundStatus()
                                            == InnovationRoundStatus.COMPLETE);
            if (announcementStarted(round, today) || ended) {
                // hết thời gian biểu quyết cấp Trường:
                // chốt phiếu còn treo và đóng hội đồng Trường (tab kết quả chung cuộc)
                int votesSettled = councils.settleSchoolCouncils(round.getId());
                if (votesSettled > 0)
                    log.info("Settled {} school votes of round {}", votesSettled, round.getId());
            }
            if (round.getInnovationRoundStatus() == InnovationRoundStatus.ACTIVE && ended) {
                round.setInnovationRoundStatus(InnovationRoundStatus.COMPLETE);
                rounds.save(round);
                completed++;
                clearNotifications(round.getId());
            }
        }
        if (completed > 0)
            log.info("Completed {} innovation rounds past their end date", completed);
    }

    /** Đợt xong: thông báo nghi trùng / yêu cầu chấm lại của đợt không còn việc gì để làm. */
    private void clearNotifications(String roundId) {
        var links = new java.util.ArrayList<String>();
        innovations.findIdsByRoundId(roundId).forEach(id -> links.add("/innovations/" + id));
        councilRepository
                .findByInnovationRound_Id(roundId)
                .forEach(c -> links.add("/councils/" + c.getId()));
        int n =
                notifications.deleteByLinks(
                        java.util.EnumSet.of(
                                fit.iuh.notification.entity.Notification.Type.DUPLICATE_SUSPECTED,
                                fit.iuh.notification.entity.Notification.Type.RESCORE_REQUESTED,
                                fit.iuh.notification.entity.Notification.Type
                                        .SCORE_DEVIATION_FLAGGED,
                                fit.iuh.notification.entity.Notification.Type
                                        .SCORING_DEADLINE_SOON),
                        links);
        if (n > 0) log.info("Round {} completed: removed {} notifications", roundId, n);
    }

    static boolean announcementStarted(InnovationRound round, LocalDate today) {
        if (round.getInnovationRoundStatus() == InnovationRoundStatus.DRAFT
                || round.getInnovationRoundStatus() == InnovationRoundStatus.DISABLED
                || round.getInnovationPhases() == null) return false;
        return round.getInnovationPhases().stream()
                .anyMatch(
                        p ->
                                p.getPhaseType() == PhaseTypeEnum.ANNOUNCEMENT
                                        && p.getStartDate() != null
                                        && !today.isBefore(
                                                InnovationSchedule.day(p.getStartDate())));
    }
}
