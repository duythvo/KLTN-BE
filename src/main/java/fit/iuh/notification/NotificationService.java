package fit.iuh.notification;

import java.time.Instant;
import java.util.*;

/**
 * Thông báo trong ứng dụng (PHASE-09 Giai đoạn 4). Gửi thông báo đi qua {@link #send}; đọc / đánh
 * dấu đã đọc luôn theo người đang đăng nhập.
 */
public interface NotificationService {
    /** Một thông báo cần gửi. {@code dedupKey} khác null thì mỗi key chỉ gửi một lần. */
    public record Message(
            String userId,
            String title,
            String content,
            Notification.Type type,
            String link,
            String dedupKey) {}

    public record NotificationDto(
            String id,
            String title,
            String content,
            Notification.Type type,
            String referenceLink,
            boolean read,
            Instant createdAt) {
        static NotificationDto of(Notification n) {
            return new NotificationDto(
                    n.getId(),
                    n.getTitle(),
                    n.getContent(),
                    n.getType(),
                    n.getReferenceLink(),
                    n.isRead(),
                    n.getCreatedAt());
        }
    }

    public record PageDto(List<NotificationDto> items, long total, int page, int size) {}

    int send(Collection<Message> messages);

    PageDto mine(int page, int size);

    long unreadCount();

    NotificationDto markRead(String id);

    int markAllRead();

    /**
     * Xoá thông báo các loại cho trước trỏ tới các đường dẫn này (đợt sáng kiến kết thúc, sáng kiến
     * bị xoá).
     */
    int deleteByLinks(
            java.util.Collection<Notification.Type> types, java.util.Collection<String> links);
}
