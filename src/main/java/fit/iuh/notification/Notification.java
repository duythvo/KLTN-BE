package fit.iuh.notification;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;

/** Một thông báo trong ứng dụng gửi tới một người dùng (hiển thị ở chuông thông báo). */
@Entity
@Table(name = "ees_notifications",
        uniqueConstraints = @UniqueConstraint(name = "uk_notification_dedup", columnNames = "dedup_key"),
        indexes = @Index(name = "idx_notification_user_unread", columnList = "user_id, is_read, created_at"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class Notification {

    public enum Type {
        /** Nhắc hạn nộp hồ sơ tự đánh giá cá nhân. */
        REMINDER_DEADLINE,
        /** Hồ sơ bị lãnh đạo đơn vị trả về, kèm lý do. */
        DOSSIER_RETURNED,
        /** Hồ sơ được trưởng đơn vị duyệt, đưa vào danh sách bình xét thi đua. */
        DOSSIER_APPROVED,
        /** Điểm xếp loại tháng đã được Phòng TC-HC ban hành. */
        MONTHLY_RATING_PUBLISHED,
        /** Lô điểm tháng do Thư ký nạp bị TC-HC trả lại. */
        MONTHLY_RATING_BATCH_REJECTED,
        /** Nhắc trưởng đơn vị trước mốc (chốt danh sách bình xét). */
        REMINDER_REVIEW_DEADLINE,
        /** Đợt đánh giá được mở / mở lại hoặc gia hạn kê khai. */
        PERIOD_OPENED,
        /** Thư ký khoa gửi lô điểm tháng, chờ Phòng TC-HC duyệt. */
        MONTHLY_RATING_BATCH_SUBMITTED,
        /** Hồ sơ của cán bộ được nộp hộ. */
        DOSSIER_PROXY_SUBMITTED,
        /** Có hồ sơ mới nộp / nộp lại chờ duyệt (tổng hợp hằng ngày, nộp lại thì báo ngay). */
        DOSSIER_PENDING_REVIEW,
        /** Lịch sử thi đua được xác thực hoặc bị từ chối. */
        HISTORY_REVIEWED,
        /** Được gán làm trưởng đơn vị. */
        UNIT_HEAD_ASSIGNED,
        /** Đơn vị mở vòng bỏ phiếu điện tử trong cuộc họp bình xét. */
        VOTE_OPENED,
        /** Đợt được phát hành: thư ký các đơn vị nạp điểm xếp loại tháng. */
        RATING_IMPORT_REQUESTED,
        /** Được chọn làm thư ký cuộc họp: ký biên bản họp thi đua (Mẫu 2). */
        MINUTES_SIGN_REQUESTED,
        /** Thư ký cuộc họp đã ký / báo sai biên bản. */
        MINUTES_SIGNED,
        MINUTES_REJECTED,
        /** Đợt tự chuyển sang giai đoạn mới (hết hạn giai đoạn trước): báo người phụ trách giai đoạn mới. */
        STAGE_STARTED,
        /** Đơn vị họp bình xét xong: báo viên chức kết quả của mình. */
        MEETING_RESULT,
        /** Nhà trường ban hành quyết định khen thưởng: báo người có tên. */
        DECISION_ISSUED,
        /** Bình xét online: vòng 1 có người không quá 50% — Trưởng khoa cần xếp loại lại trước vòng 2. */
        RERATE_NEEDED,
        /** Bình xét online: Trưởng khoa xếp loại lại hồ sơ của mình (kèm lý do). */
        UNIT_RERATED,
        /** Sáng kiến: người quản lý hội đồng yêu cầu thành viên chấm lại phiếu bị lệch (kèm lý do). */
        RESCORE_REQUESTED,
        /** Sáng kiến: phiếu chấm vừa bị đánh dấu lệch — báo người tạo hội đồng để yêu cầu chấm lại hoặc chấp nhận. */
        SCORE_DEVIATION_FLAGGED,
        /** Sáng kiến: còn ≤ 2 ngày tới hạn chấm mà thành viên chưa chấm đủ — nhắc thành viên và người tạo hội đồng. */
        SCORING_DEADLINE_SOON,
        /** AI kiểm tra trùng: sáng kiến Nghi trùng / Trùng cao với sáng kiến khác (tham khảo). */
        DUPLICATE_SUSPECTED,
        /** Sáng kiến: chia lại bài giữa các hội đồng — báo thành viên hội đồng mất bài / nhận thêm bài. */
        INNOVATION_REASSIGNED,
        /** Sáng kiến được công nhận theo quyết định công bố. */
        INNOVATION_RECOGNIZED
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
