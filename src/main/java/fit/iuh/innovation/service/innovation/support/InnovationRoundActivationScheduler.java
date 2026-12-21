package fit.iuh.innovation.service.innovation.support;

import fit.iuh.innovation.service.innovation.InnovationRoundLifecycleService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Việc hằng ngày của đợt (công bố, kết thúc). Đợt không tự kích hoạt theo ngày: ADMIN / QLKH bấm
 * "Kích hoạt".
 */
@Component
@RequiredArgsConstructor
public class InnovationRoundActivationScheduler {
    private final InnovationRoundLifecycleService lifecycle;

    /** Chạy việc hằng ngày của các đợt (tên giữ lại từ khi còn tự kích hoạt đợt theo ngày). */
    @Scheduled(cron = "0 0 0 * * *", zone = "Asia/Ho_Chi_Minh")
    @EventListener(ApplicationReadyEvent.class)
    public void activateDueRounds() {
        lifecycle.runDaily();
    }
}
