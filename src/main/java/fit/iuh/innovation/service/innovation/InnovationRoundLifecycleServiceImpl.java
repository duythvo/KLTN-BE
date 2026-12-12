package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.entity.InnovationRound;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;
import fit.iuh.innovation.entity.enums.PhaseTypeEnum;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

/**
 * Daily round housekeeping:
 * - publication: once a round's ANNOUNCEMENT phase has started, innovations the school council approved
 *   (TRUONG_APPROVED) become recognized (FINAL_APPROVED);
 * - completion: ACTIVE rounds whose end date has passed become COMPLETE.
 * Both are idempotent, so running at startup catches days the server was down.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class InnovationRoundLifecycleServiceImpl implements InnovationRoundLifecycleService {
    private final InnovationRoundRepository rounds;
    private final InnovationRepository innovations;
    private final fit.iuh.innovation.service.council.CouncilService councils;
    private final fit.iuh.innovation.repository.council.CouncilRepository councilRepository;
    private final fit.iuh.notification.NotificationService notifications;

    @Transactional
    @CacheEvict(value = {"innovations", "innovation", "innovation-rounds", "innovation-round", "councils"}, allEntries = true)
    public void runDaily() {
        LocalDate today = InnovationSchedule.today();
        int published = 0, completed = 0;
        int reminded = councils.remindMissingScores(today);
        if (reminded > 0) log.info("Sent {} scoring reminders", reminded);
        int placed = councils.placeWaitingInnovations(today);
        if (placed > 0) log.info("Placed {} late submissions into open faculty councils", placed);
        int settled = councils.concludeExpiredKhoaCouncils(today);
        if (settled > 0) log.info("Settled {} innovations of faculty councils past their deadline", settled);
        // publishSchoolApproved clears the persistence context: run it after the loop, or the next rounds are detached
        java.util.List<String> toPublish = new java.util.ArrayList<>();
        for (InnovationRound round : rounds.findAll()) {
            boolean ended = round.getEndDate() != null && today.isAfter(InnovationSchedule.day(round.getEndDate()))
                    && (round.getInnovationRoundStatus() == InnovationRoundStatus.ACTIVE
                        || round.getInnovationRoundStatus() == InnovationRoundStatus.COMPLETE);
            if (announcementStarted(round, today) || ended) {
                toPublish.add(round.getId());
                // school voting is over: settle pending votes and close the school council (final results tab)
                int votesSettled = councils.settleSchoolCouncils(round.getId());
                if (votesSettled > 0) log.info("Settled {} school votes of round {}", votesSettled, round.getId());
            }
            if (round.getInnovationRoundStatus() == InnovationRoundStatus.ACTIVE && ended) {
                round.setInnovationRoundStatus(InnovationRoundStatus.COMPLETE);
                rounds.save(round);
                completed++;
                clearNotifications(round.getId());
            }
        }
        rounds.flush(); // completed statuses are written before the publish query clears the context
        for (String roundId : toPublish) published += innovations.publishSchoolApproved(roundId);
        if (published > 0) log.info("Published {} school-approved innovations", published);
        if (completed > 0) log.info("Completed {} innovation rounds past their end date", completed);
    }

    /** Đợt xong: thông báo nghi trùng / yêu cầu chấm lại của đợt không còn việc gì để làm. */
    private void clearNotifications(String roundId) {
        var links = new java.util.ArrayList<String>();
        innovations.findIdsByRoundId(roundId).forEach(id -> links.add("/innovations/" + id));
        councilRepository.findByInnovationRound_Id(roundId).forEach(c -> links.add("/councils/" + c.getId()));
        int n = notifications.deleteByLinks(java.util.EnumSet.of(fit.iuh.notification.Notification.Type.DUPLICATE_SUSPECTED,
                fit.iuh.notification.Notification.Type.RESCORE_REQUESTED, fit.iuh.notification.Notification.Type.SCORE_DEVIATION_FLAGGED,
                fit.iuh.notification.Notification.Type.SCORING_DEADLINE_SOON), links);
        if (n > 0) log.info("Round {} completed: removed {} notifications", roundId, n);
    }

    static boolean announcementStarted(InnovationRound round, LocalDate today) {
        if (round.getInnovationRoundStatus() == InnovationRoundStatus.DRAFT
                || round.getInnovationRoundStatus() == InnovationRoundStatus.DISABLED
                || round.getInnovationPhases() == null) return false;
        return round.getInnovationPhases().stream().anyMatch(p -> p.getPhaseType() == PhaseTypeEnum.ANNOUNCEMENT
                && p.getStartDate() != null && !today.isBefore(InnovationSchedule.day(p.getStartDate())));
    }
}
