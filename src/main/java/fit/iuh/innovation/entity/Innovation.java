package fit.iuh.innovation.entity;

import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.shared.entity.User;
import jakarta.persistence.*;
import java.util.Date;
import java.util.HashSet;
import java.util.Set;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Hồ sơ sáng kiến: tác giả, đồng tác giả, đợt, trạng thái xét duyệt, có chấm điểm hay chỉ theo dõi.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "innovations")
@EntityListeners(AuditingEntityListener.class)
public class Innovation {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @Column(name = "innovation_name")
    String innovationName;

    @Enumerated(EnumType.STRING)
    InnovationStatus status;

    @Builder.Default boolean isScore = false;

    @Column(name = "created_by")
    String createdBy;

    @Column(name = "update_by")
    String updateBy;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    Date updatedAt;

    String basicText;

    /** Lần nộp đầu tiên (Phase 19: thứ tự nộp cho AI kiểm tra trùng). */
    @Column(name = "submitted_at")
    Date submittedAt;

    /** Nộp sau ngày kết thúc giai đoạn Nộp (trong khoảng "Nộp trễ đến"). */
    @Builder.Default
    @Column(name = "late_submitted", nullable = false)
    boolean lateSubmitted = false;

    /** Sáng kiến không chấm điểm: lúc / người (họ tên) Khoa duyệt thẳng hoặc không duyệt. */
    @Column(name = "khoa_decided_at")
    Date khoaDecidedAt;

    @Column(name = "khoa_decided_by")
    String khoaDecidedBy;

    @OneToMany(mappedBy = "innovation", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<Attachment> attachments = new HashSet<>();

    @OneToMany(mappedBy = "innovation", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    @org.hibernate.annotations.BatchSize(size = 100)
    @OrderBy("sortOrder ASC, id ASC")
    Set<CoInnovation> coInnovation = new HashSet<>();

    @OneToMany(mappedBy = "innovation", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<ReviewScore> reviewScores = new HashSet<>();

    @OneToMany(mappedBy = "innovation", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<GeneratedDocument> generatedDocuments = new HashSet<>();

    @ManyToOne
    @JoinColumn(name = "innovation_round_id")
    InnovationRound innovationRound;

    @ManyToOne
    @JoinColumn(name = "user_id")
    User user;

    /** Quyết định công bố đã công nhận sáng kiến (null: chưa công bố). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recognition_decision_id")
    RecognitionDecision recognitionDecision;
}
