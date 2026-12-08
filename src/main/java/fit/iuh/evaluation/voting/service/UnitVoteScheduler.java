package fit.iuh.evaluation.voting.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Bình xét online: mỗi 30 giây mở / đóng các vòng bỏ phiếu đơn vị tới giờ theo lịch Trưởng khoa đặt. */
@Component
@RequiredArgsConstructor
@Slf4j
public class UnitVoteScheduler {
    private final VotingService votingService;
    /** Phân hệ Đánh giá tạm ngưng (ees.enabled=false) → không mở / đóng vòng bỏ phiếu. */
    @org.springframework.beans.factory.annotation.Value("${ees.enabled:false}")
    private boolean eesEnabled;

    @Scheduled(fixedDelay = 30_000, initialDelay = 30_000)
    public void run() {
        if (!eesEnabled) return;
        try {
            votingService.advanceUnitSchedules();
        } catch (Exception e) {
            log.warn("Lịch bỏ phiếu đơn vị lỗi: {}", e.getMessage());
        }
    }
}
