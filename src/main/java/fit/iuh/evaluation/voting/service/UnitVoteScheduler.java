package fit.iuh.evaluation.voting.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Bình xét online: mỗi 20 giây mở / đóng các vòng bỏ phiếu đơn vị tới giờ theo lịch Trưởng khoa đặt. */
@Component
@RequiredArgsConstructor
@Slf4j
public class UnitVoteScheduler {
    private final VotingService votingService;

    @Scheduled(fixedDelay = 20_000, initialDelay = 20_000)
    public void run() {
        try {
            votingService.advanceUnitSchedules();
        } catch (Exception e) {
            log.warn("Lịch bỏ phiếu đơn vị lỗi: {}", e.getMessage());
        }
    }
}
