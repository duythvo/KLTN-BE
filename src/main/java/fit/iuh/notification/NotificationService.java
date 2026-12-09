package fit.iuh.notification;

import fit.iuh.shared.entity.User;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Thông báo trong ứng dụng (PHASE-09 Giai đoạn 4).
 * Gửi thông báo đi qua {@link #send}; đọc / đánh dấu đã đọc luôn theo người đang đăng nhập.
 */
public interface NotificationService {
    /** Một thông báo cần gửi. {@code dedupKey} khác null thì mỗi key chỉ gửi một lần. */
    public record Message(String userId, String title, String content, Notification.Type type, String link, String dedupKey) {
    }

    public record NotificationDto(String id, String title, String content, Notification.Type type,
                                  String referenceLink, boolean read, Instant createdAt) {
        static NotificationDto of(Notification n) {
            return new NotificationDto(n.getId(), n.getTitle(), n.getContent(), n.getType(),
                    n.getReferenceLink(), n.isRead(), n.getCreatedAt());
        }
    }

    public record PageDto(List<NotificationDto> items, long total, int page, int size) {
    }

    int send(Collection<Message> messages);
    PageDto mine(int page, int size);
    long unreadCount();
    NotificationDto markRead(String id);
    int markAllRead();
    /** Đợt đánh giá kết thúc: xoá thông báo việc cần làm (mời bỏ phiếu, mở đợt, nhắc hạn…) đã tạo tới lúc này; giữ thông báo kết quả. */
    int purgeActionNotifications();
    /** Xoá thông báo các loại cho trước trỏ tới các đường dẫn này (đợt sáng kiến kết thúc, sáng kiến bị xoá). */
    int deleteByLinks(java.util.Collection<Notification.Type> types, java.util.Collection<String> links);
}
