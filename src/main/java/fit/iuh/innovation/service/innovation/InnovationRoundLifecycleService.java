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
public interface InnovationRoundLifecycleService {
    void runDaily();
}
