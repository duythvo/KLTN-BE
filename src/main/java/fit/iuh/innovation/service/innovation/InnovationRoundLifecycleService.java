package fit.iuh.innovation.service.innovation;

/**
 * Daily round housekeeping: - publication: once a round's ANNOUNCEMENT phase has started,
 * innovations the school council approved (TRUONG_APPROVED) become recognized (FINAL_APPROVED); -
 * completion: ACTIVE rounds whose end date has passed become COMPLETE. Both are idempotent, so
 * running at startup catches days the server was down.
 */
public interface InnovationRoundLifecycleService {
    void runDaily();
}
