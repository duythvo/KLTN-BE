package fit.iuh.innovation.entity;

import jakarta.persistence.*;
import java.util.Date;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import tools.jackson.databind.JsonNode;

/**
 * Phiếu chấm của một thành viên hội đồng cho một sáng kiến: điểm, nội dung chi tiết và trạng thái
 * lệch.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "review_score")
@EntityListeners(AuditingEntityListener.class)
public class ReviewScore {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "review_score_id")
    String id;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "cotent", columnDefinition = "jsonb")
    private JsonNode content;

    @Column(name = "score_level")
    String scoreLevel;

    @Column(name = "actual_score")
    Integer actualScore;

    @Column(name = "created_at")
    Date createdAt;

    @Column(name = "update_at")
    Date updatedAt;

    @Column(name = "created_by")
    String createdBy;

    @Column(name = "updated_by")
    String updatedBy;

    @ManyToOne
    @JoinColumn(name = "innovation_id")
    Innovation innovation;

    @ManyToOne
    @JoinColumn(name = "innovation_decision_id")
    InnovationDecision innovationDecision;

    @ManyToOne
    @JoinColumn(name = "council_member_id")
    CouncilMember councilMember;

    /**
     * Kết quả kiểm tra chấm lệch — xem {@link
     * fit.iuh.innovation.service.council.support.ScoreDeviationRules}.
     */
    @Enumerated(EnumType.STRING)
    @Column(
            name = "deviation_status",
            nullable = false,
            columnDefinition = "varchar(32) default 'NONE'")
    @Builder.Default
    DeviationStatus deviationStatus = DeviationStatus.NONE;

    /** Tổng điểm − trung vị tổng điểm của các thành viên khác (âm: chấm thấp hơn). */
    @Column(name = "deviation_value")
    Double deviationValue;

    /** Chi tiết: trung vị, các tiêu chí lệch, có làm lật kết quả Đạt/Không đạt không. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "deviation_detail", columnDefinition = "jsonb")
    JsonNode deviationDetail;

    /** Lý do của người quản lý hội đồng khi yêu cầu chấm lại / chấp nhận phiếu lệch. */
    @Column(name = "deviation_reason", columnDefinition = "text")
    String deviationReason;

    @Column(name = "deviation_resolved_by")
    String deviationResolvedBy;

    @Column(name = "deviation_resolved_at")
    Date deviationResolvedAt;

    @Column(name = "rescore_count", nullable = false, columnDefinition = "integer default 0")
    @Builder.Default
    Integer rescoreCount = 0;

    public enum DeviationStatus {
        /** Không lệch (hoặc chưa đủ phiếu để so). */
        NONE,
        /** Lệch, chờ người quản lý hội đồng xử lý. */
        FLAGGED,
        /** Đã yêu cầu người chấm chấm lại. */
        RESCORE_REQUESTED,
        /** Người quản lý chấp nhận phiếu lệch (có lý do). */
        ACCEPTED,
        /** Hết hạn hội đồng mà chưa xử lý — đã chốt theo điểm hiện có. */
        EXPIRED;

        public boolean pending() {
            return this == FLAGGED || this == RESCORE_REQUESTED;
        }
    }
}
