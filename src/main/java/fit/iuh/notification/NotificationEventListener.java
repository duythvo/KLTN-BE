package fit.iuh.notification;

import fit.iuh.evaluation.entity.EvaluationPeriod;
import fit.iuh.evaluation.event.DossierApprovedEvent;
import fit.iuh.evaluation.event.DossierReturnedEvent;
import fit.iuh.evaluation.event.MonthlyRatingBatchRejectedEvent;
import fit.iuh.evaluation.event.MonthlyRatingsPublishedEvent;
import fit.iuh.evaluation.event.NotifyEvent;
import fit.iuh.evaluation.repository.EvaluationPeriodRepository;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

/**
 * Chuyển sự kiện nghiệp vụ thành thông báo. Chạy SAU KHI transaction nghiệp vụ commit (rollback thì không gửi)
 * và bất đồng bộ (không làm chậm request).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationEventListener {

    static final String DOSSIER_LINK = "/evaluation/my-dossier";
    static final String MONTHLY_RATINGS_LINK = "/admin/monthly-ratings";

    private final NotificationService notifications;
    private final EvaluationPeriodRepository periods;
    private final UserRepository users;
    /** Tìm người duyệt (chi bộ / trưởng đơn vị) — dùng chung logic với nhắc hạn. Field injection để không đổi constructor. */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private NotificationScheduler recipients;

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onDossierReturned(DossierReturnedEvent e) {
        String reason = e.reason() != null && !e.reason().isBlank() ? e.reason().trim() : "(không ghi lý do)";
        notifications.send(List.of(new NotificationService.Message(e.userId(),
                "Hồ sơ tự đánh giá bị trả về" + periodSuffix(e.periodId()),
                "Lý do: " + reason + ". Vui lòng cập nhật và nộp lại hồ sơ.",
                Notification.Type.DOSSIER_RETURNED, DOSSIER_LINK,
                null)));
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onDossierApproved(DossierApprovedEvent e) {
        if (e.userIds() == null || e.userIds().isEmpty()) return;
        String title = "Hồ sơ tự đánh giá đã được duyệt" + periodSuffix(e.periodId());
        List<NotificationService.Message> messages = e.userIds().stream()
                .map(userId -> new NotificationService.Message(userId, title,
                        "Trưởng đơn vị đã duyệt hồ sơ của bạn. Hồ sơ được đưa vào danh sách bình xét thi đua cá nhân của đơn vị.",
                        Notification.Type.DOSSIER_APPROVED, DOSSIER_LINK, null))
                .toList();
        notifications.send(messages);
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onMonthlyRatingsPublished(MonthlyRatingsPublishedEvent e) {
        String title = "Điểm xếp loại tháng đã được ban hành" + periodSuffix(e.periodId());
        List<NotificationService.Message> messages = e.userIds().stream()
                .map(userId -> new NotificationService.Message(userId, title,
                        "Phòng TC-HC đã ban hành kết quả xếp loại tháng. Xem lưới 12 tháng và điều kiện danh hiệu trong hồ sơ tự đánh giá.",
                        Notification.Type.MONTHLY_RATING_PUBLISHED, DOSSIER_LINK,
                        "PUBLISHED:" + e.batchId() + ":" + userId))
                .toList();
        int sent = notifications.send(messages);
        log.info("Đã gửi {} thông báo ban hành điểm tháng (lô {}).", sent, e.batchId());
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onMonthlyRatingBatchRejected(MonthlyRatingBatchRejectedEvent e) {
        users.findByPersonalId(e.submittedByPersonalId()).ifPresent(submitter ->
                notifications.send(List.of(new NotificationService.Message(submitter.getId(),
                        "Lô điểm tháng bị Phòng TC-HC trả lại" + periodSuffix(e.periodId()),
                        "Lý do: " + e.reason() + ". Vui lòng sửa tệp và nạp lại.",
                        Notification.Type.MONTHLY_RATING_BATCH_REJECTED, MONTHLY_RATINGS_LINK,
                        "REJECTED:" + e.batchId()))));
    }

    /** Sự kiện thông báo dùng chung: xác định người nhận theo audience rồi gửi (bỏ qua người đang thao tác không cần). */
    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onNotify(NotifyEvent e) {
        java.util.Set<String> to = new java.util.LinkedHashSet<>();
        switch (e.audience()) {
            case USERS -> { if (e.userIds() != null) to.addAll(e.userIds()); }
            case EVALUATED_STAFF -> users.findAll().stream()
                    .filter(u -> u.isEvaluatedStaff() && u.getDepartment() != null).map(u -> u.getId()).forEach(to::add);
            case ROLE -> users.findByRoles_Name(e.audienceKey()).stream()
                    .filter(u -> !u.isDisabled()).map(u -> u.getId()).forEach(to::add);
            case UNIT_APPROVERS -> { if (recipients != null && e.audienceKey() != null) to.addAll(recipients.unitApprovers(e.audienceKey())); }
            case PARTY_REVIEWERS -> { if (recipients != null && e.audienceKey() != null) to.addAll(recipients.partyReviewers(e.audienceKey())); }
        }
        Notification.Type type = Notification.Type.valueOf(e.type());
        int sent = notifications.send(to.stream().filter(java.util.Objects::nonNull)
                .map(userId -> new NotificationService.Message(userId, e.title(), e.content(), type, e.link(),
                        e.dedupKey() == null ? null : e.dedupKey() + ":" + userId))
                .toList());
        log.info("Thông báo {}: đã gửi {} / {} người nhận.", type, sent, to.size());
    }

    private String periodSuffix(String periodId) {
        return periodId == null ? "" : periods.findById(periodId).map(EvaluationPeriod::getName)
                .map(name -> " — " + name).orElse("");
    }
}
