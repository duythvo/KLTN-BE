package fit.iuh.notification.entity;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;
import lombok.experimental.FieldDefaults;

/** Một thông báo trong ứng dụng gửi tới một người dùng (hiển thị ở chuông thông báo). */
@Entity
@Table(
        name = "notifications",
        uniqueConstraints =
                @UniqueConstraint(name = "uk_notification_dedup", columnNames = "dedup_key"),
        indexes =
                @Index(
                        name = "idx_notification_user_unread",
                        columnList = "user_id, is_read, created_at"))
/**
 * Thông báo gửi tới một người dùng: tiêu đề, nội dung, loại, link tới trang liên quan, đã đọc chưa.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class Notification {

    /** Loại thông báo. */
    public enum Type {
        /** Đợt / khoa đổi thời gian giai đoạn — báo người liên quan. */
        PHASE_SCHEDULE_CHANGED,
        /** QTV khoa đề nghị Phòng QLKH gia hạn giai đoạn của đợt. */
        EXTENSION_REQUESTED,
        /**
         * Sáng kiến: người quản lý hội đồng yêu cầu thành viên chấm lại phiếu bị lệch (kèm lý do).
         */
        RESCORE_REQUESTED,
        /**
         * Sáng kiến: phiếu chấm vừa bị đánh dấu lệch — báo người tạo hội đồng để yêu cầu chấm lại
         * hoặc chấp nhận.
         */
        SCORE_DEVIATION_FLAGGED,
        /**
         * Sáng kiến: còn ≤ 2 ngày tới hạn chấm mà thành viên chưa chấm đủ — nhắc thành viên và
         * người tạo hội đồng.
         */
        SCORING_DEADLINE_SOON,
        /** AI kiểm tra trùng: sáng kiến Nghi trùng / Trùng cao với sáng kiến khác (tham khảo). */
        DUPLICATE_SUSPECTED,
        /**
         * Sáng kiến: chia lại bài giữa các hội đồng — báo thành viên hội đồng mất bài / nhận thêm
         * bài.
         */
        INNOVATION_REASSIGNED,
        /** Sáng kiến được công nhận theo quyết định công bố. */
        INNOVATION_RECOGNIZED,
        /** Trưởng đơn vị (QTV khoa) đã ký xác nhận văn bản của sáng kiến (Mẫu 2). */
        DOCUMENT_SIGNED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @Column(name = "user_id", nullable = false)
    String userId;

    @Column(nullable = false)
    String title;

    @Column(columnDefinition = "TEXT")
    String content;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    Type type;

    /** Đường dẫn trong frontend để điều hướng khi bấm vào thông báo. */
    @Column(name = "reference_link", length = 500)
    String referenceLink;

    @Column(name = "is_read", nullable = false)
    @Builder.Default
    boolean read = false;

    @Column(name = "read_at")
    Instant readAt;

    @Column(name = "dedup_key")
    String dedupKey;

    @Column(name = "created_at", nullable = false)
    Instant createdAt;
}
