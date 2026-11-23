package fit.iuh.evaluation.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Một lô điểm xếp loại tháng do Thư ký Khoa nạp (chờ Phòng TC-HC duyệt) hoặc do TC-HC nạp (ban hành ngay).
 * Điểm trong lô chỉ có hiệu lực khi lô được ban hành (PUBLISHED) — lúc đó được chép sang ees_monthly_ratings.
 */
@Entity
@Table(name = "ees_monthly_rating_batches",
        indexes = @Index(name = "idx_mr_batch_period_dept", columnList = "period_id, department_id, status"))
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class MonthlyRatingBatch {

    public enum Status {
        /** Thư ký đã nạp, đang kiểm tra lại (xác nhận tháng trống) — chưa gửi TC-HC. */
        DRAFT,
        /** Thư ký đã gửi, chờ TC-HC duyệt. */
        SUBMITTED,
        /** TC-HC đã ban hành: điểm đã chép vào bảng chính thức. */
        PUBLISHED,
        /** TC-HC trả lại kèm lý do. */
        REJECTED,
        /** Bị thay thế bởi lô mới do chính đơn vị nạp lại trước khi được duyệt. */
        WITHDRAWN
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "period_id", nullable = false)
    EvaluationPeriod period;

    /** null = TC-HC nạp cho toàn trường. */
    @Column(name = "department_id")
    String departmentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    Status status;

    @Column(name = "source_file_name")
    String sourceFileName;

    @Column(name = "item_count", nullable = false)
    int itemCount;

    @Column(name = "submitted_by")
    String submittedBy;

    @Column(name = "submitted_at", nullable = false)
    Instant submittedAt;

    @Column(name = "reviewed_by")
    String reviewedBy;

    @Column(name = "reviewed_at")
    Instant reviewedAt;

    @Column(name = "reject_reason", length = 500)
    String rejectReason;

    /** JSON mảng userId của mọi dòng trong tệp (kể cả dòng để trống hết các tháng). */
    @Column(name = "file_user_ids", columnDefinition = "TEXT")
    String fileUserIds;

    /** JSON {userId: {"by": personalId, "at": ISO}} — người có tháng trống đã được xác nhận "không được đánh giá". */
    @Column(name = "missing_confirmations", columnDefinition = "TEXT")
    String missingConfirmations;

    @OneToMany(mappedBy = "batch", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    List<MonthlyRatingBatchItem> items = new ArrayList<>();
}
