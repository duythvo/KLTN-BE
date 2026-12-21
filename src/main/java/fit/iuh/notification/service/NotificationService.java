package fit.iuh.notification.service;

import fit.iuh.notification.entity.Notification;
import java.time.Instant;
import java.util.*;

/**
 * Thông báo trong ứng dụng (PHASE-09 Giai đoạn 4). Gửi thông báo đi qua {@link #send}; đọc / đánh
 * dấu đã đọc luôn theo người đang đăng nhập.
 */
public interface NotificationService {
    /** Một thông báo cần gửi. {@code dedupKey} khác null thì mỗi key chỉ gửi một lần. */
    /**
     * Một thông báo cần gửi. {@code dedupKey}: khóa chống gửi trùng (null = không chống trùng).
     * Khóa là duy nhất trên toàn bảng (uk_notification_dedup), không theo từng người nhận: gửi cùng
     * một việc cho nhiều người thì khóa phải chứa userId, nếu không chỉ người đầu tiên nhận được.
     */
    public record Message(
            String userId,
            String title,
            String content,
            Notification.Type type,
            String link,
            String dedupKey) {}

    /** Một thông báo trả về cho giao diện. */
    public record NotificationDto(
            String id,
            String title,
            String content,
            Notification.Type type,
            String referenceLink,
            boolean read,
            Instant createdAt) {
        public static NotificationDto of(Notification n) {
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

    /** Một trang thông báo. */
    public record PageDto(List<NotificationDto> items, long total, int page, int size) {}

    /**
     * Gửi các thông báo; bỏ qua thông báo có {@code dedupKey} đã gửi trước đó hoặc trùng trong cùng
     * lô. Trả về số thông báo đã tạo.
     */
    int send(Collection<Message> messages);

    /** Thông báo của người đang đăng nhập, mới nhất trước. */
    PageDto mine(int page, int size);

    /** Số thông báo chưa đọc của người đang đăng nhập. */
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
