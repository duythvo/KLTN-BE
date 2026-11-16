package fit.iuh.innovation.service.innovation;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class InnovationRoundActivationScheduler {
    private final InnovationRoundService roundService;
    private final InnovationRoundLifecycleService lifecycle;

    @Scheduled(cron = "0 0 0 * * *", zone = "Asia/Ho_Chi_Minh")
    @EventListener(ApplicationReadyEvent.class)
    public void activateDueRounds() {
        roundService.activateDueInnovationRounds();
        lifecycle.runDaily();
    }
}
