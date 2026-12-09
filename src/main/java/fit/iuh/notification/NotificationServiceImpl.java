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
@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    private final NotificationRepository notifications;
    private final UserRepository users;

    /**
     * Gửi nhiều thông báo trong một transaction riêng; bỏ qua thông báo có dedupKey đã gửi trước đó.
     *
     * @return số thông báo thực sự được tạo
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int send(Collection<Message> messages) {
        if (messages == null || messages.isEmpty()) return 0;
        Set<String> keys = messages.stream().map(Message::dedupKey).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<String> alreadySent = keys.isEmpty() ? Set.of()
                : notifications.findByDedupKeyIn(keys).stream().map(Notification::getDedupKey).collect(Collectors.toSet());

        Instant now = Instant.now();
        Set<String> seen = new HashSet<>();
        List<Notification> toSave = new ArrayList<>();
        for (Message m : messages) {
            if (m.userId() == null) continue;
            if (m.dedupKey() != null && (alreadySent.contains(m.dedupKey()) || !seen.add(m.dedupKey()))) continue;
            toSave.add(Notification.builder().userId(m.userId()).title(m.title()).content(m.content())
                    .type(m.type()).referenceLink(m.link()).dedupKey(m.dedupKey()).createdAt(now).build());
        }
        if (toSave.isEmpty()) return 0;
        try {
            notifications.saveAll(toSave);
            return toSave.size();
        } catch (DataIntegrityViolationException race) {
            // Hai máy chủ cùng gửi một đợt nhắc: bản kia đã ghi trước, bỏ qua lần này
            log.warn("Bỏ qua {} thông báo do trùng dedupKey (có tiến trình khác đã gửi).", toSave.size());
            return 0;
        }
    }

    @Transactional(readOnly = true)
    public PageDto mine(int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 50);
        int safePage = Math.max(page, 0);
        Page<Notification> p = notifications.findByUserIdOrderByCreatedAtDesc(me().getId(), PageRequest.of(safePage, safeSize));
        return new PageDto(p.getContent().stream().map(NotificationDto::of).toList(), p.getTotalElements(), safePage, safeSize);
    }

    @Transactional(readOnly = true)
    public long unreadCount() {
        return notifications.countByUserIdAndReadFalse(me().getId());
    }

    @Transactional
    public NotificationDto markRead(String id) {
        Notification n = notifications.findById(id)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy thông báo."));
        if (!n.getUserId().equals(me().getId())) throw new AppException(ErrorCode.UNAUTHORIZED);
        if (!n.isRead()) {
            n.setRead(true);
            n.setReadAt(Instant.now());
            n = notifications.save(n);
        }
        return NotificationDto.of(n);
    }

    @Transactional
    public int markAllRead() {
        return notifications.markAllRead(me().getId(), Instant.now());
    }

    /**
     * Loại "việc cần làm" — hết tác dụng khi đợt kết thúc. Chỉ một đợt mở tại một thời điểm, nên mọi thông báo loại này
     * tạo tới lúc đợt kết thúc đều thuộc đợt đó hoặc các đợt đã kết thúc trước. Loại không có ở đây (kết quả, lịch sử, ký…) được giữ.
     */
    static final Set<Notification.Type> ACTION_TYPES = EnumSet.of(
            Notification.Type.PERIOD_OPENED, Notification.Type.VOTE_OPENED, Notification.Type.STAGE_STARTED,
            Notification.Type.MONTHLY_RATING_PUBLISHED, Notification.Type.MONTHLY_RATING_BATCH_SUBMITTED,
            Notification.Type.MONTHLY_RATING_BATCH_REJECTED, Notification.Type.RATING_IMPORT_REQUESTED,
            Notification.Type.DOSSIER_PENDING_REVIEW, Notification.Type.DOSSIER_PROXY_SUBMITTED,
            Notification.Type.REMINDER_DEADLINE, Notification.Type.REMINDER_REVIEW_DEADLINE,
            Notification.Type.RERATE_NEEDED, Notification.Type.MINUTES_SIGN_REQUESTED);

    @Transactional
    public int purgeActionNotifications() {
        int n = notifications.deleteByTypeInAndCreatedAtBefore(ACTION_TYPES, Instant.now());
        log.info("Đợt kết thúc: đã xoá {} thông báo việc cần làm.", n);
        return n;
    }

    @Override
    @Transactional
    public int deleteByLinks(java.util.Collection<Notification.Type> types, java.util.Collection<String> links) {
        return links.isEmpty() ? 0 : notifications.deleteByTypeInAndReferenceLinkIn(types, links);
    }

    private User me() {
        return users.findByPersonalId(SecurityContextHolder.getContext().getAuthentication().getName())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));
    }
}
