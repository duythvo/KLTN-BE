package fit.iuh.evaluation.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Date;

/** Một thao tác trên hồ sơ tự đánh giá: ai, làm gì, lúc nào, lý do. Chỉ thêm, không sửa / xóa. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "ees_evaluation_action_logs",
        indexes = @Index(name = "idx_eval_action_log_evaluation", columnList = "evaluation_id, created_at"))
public class EvaluationActionLog {

    public enum Action {
        /** Nộp lần đầu. */
        SUBMITTED,
        /** Nộp lại sau khi bị trả về. */
        RESUBMITTED,
        /** Chi bộ gửi / cập nhật nhận xét (Mẫu 03). */
        PARTY_REVIEWED,
        /** Duyệt vào danh sách bình xét (trưởng đơn vị tự duyệt hồ sơ của mình cũng ghi ở đây). */
        APPROVED,
        /** Trả về để sửa, kèm lý do. */
        RETURNED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @Column(name = "evaluation_id", nullable = false, length = 36)
    String evaluationId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 30)
    Action action;

    @Column(name = "actor_personal_id", nullable = false, length = 100)
    String actorPersonalId;

    @Column(name = "actor_name")
    String actorName;

    @Column(name = "note", columnDefinition = "text")
    String note;

    @Column(name = "created_at", nullable = false)
    Date createdAt;
}
