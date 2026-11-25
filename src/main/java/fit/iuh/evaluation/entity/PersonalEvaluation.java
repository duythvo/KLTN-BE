package fit.iuh.evaluation.entity;

import fit.iuh.evaluation.engine.enums.AnnualEvaluationRating;
import fit.iuh.evaluation.entity.enums.EvaluationFormType;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.util.Date;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "ees_personal_evaluations",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_personal_eval_period_user", columnNames = {"period_id", "user_id"})
        },
        indexes = {
                @Index(name = "idx_personal_eval_period_status", columnList = "period_id, status"),
                @Index(name = "idx_personal_eval_user", columnList = "user_id"),
                @Index(name = "idx_personal_eval_party_cell", columnList = "party_cell_id, status")
        }
)
@EntityListeners(AuditingEntityListener.class)
public class PersonalEvaluation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "period_id", nullable = false)
    EvaluationPeriod period;

    @Column(name = "user_id", nullable = false)
    String userId;

    @Enumerated(EnumType.STRING)
    /** null: người kê khai chưa chọn Mẫu 01 / Mẫu 02 (bắt buộc khi nộp). */
    @Column(name = "form_type", length = 30)
    EvaluationFormType formType;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    @Builder.Default
    PersonalEvaluationStatus status = PersonalEvaluationStatus.DRAFT;

    @Enumerated(EnumType.STRING)
    @Column(name = "self_rating", nullable = false, length = 50)
    AnnualEvaluationRating selfRating;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "registered_titles_json", columnDefinition = "jsonb")
    String registeredTitlesJson; // Mảng JSON: ["TITLE_LDTT_CN", "TITLE_CSTDCS"]

    @Column(name = "strengths", columnDefinition = "text")
    String strengths;

    @Column(name = "weaknesses", columnDefinition = "text")
    String weaknesses;

    @Column(name = "remedies", columnDefinition = "text")
    String remedies;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "criteria_scores_json", columnDefinition = "jsonb")
    String criteriaScoresJson;

    @Column(name = "is_proxy")
    @Builder.Default
    Boolean isProxy = false;

    @Column(name = "proxy_user_id")
    String proxyUserId;

    @Column(name = "proxy_signature_scan_url", length = 500)
    String proxySignatureScanUrl;

    @Column(name = "is_manager")
    @Builder.Default
    Boolean isManager = false;

    @Column(name = "is_party_member")
    @Builder.Default
    Boolean isPartyMember = false;

    @Column(name = "party_cell_id")
    String partyCellId;

    @jakarta.persistence.Convert(converter = fit.iuh.shared.signature.SignatureImageConverter.class) // DB giữ khoá file, entity vẫn là data URL
    @Column(name = "signature_url", columnDefinition = "text")
    String signatureUrl;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "signed_at")
    Date signedAt;

    /** Mẫu 6: chữ ký Trưởng đơn vị (bản sao khi hoàn thành họp) — chỉ người được đơn vị bầu CSTĐCS. */
    @jakarta.persistence.Convert(converter = fit.iuh.shared.signature.SignatureImageConverter.class) // DB giữ khoá file, entity vẫn là data URL
    @Column(name = "leader_signature_url", columnDefinition = "TEXT")
    String leaderSignatureUrl;

    @Column(name = "leader_signer_name")
    String leaderSignerName;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "cstdcs_report_json", columnDefinition = "jsonb")
    String cstdcsReportJson;

    /** "Thông tin bổ sung": giá trị ô nhập tự sinh từ biến của mẫu V3 (tên biến → giá trị). */
    @Column(name = "extra_values_json", columnDefinition = "text")
    String extraValuesJson;

    @Column(name = "return_reason", columnDefinition = "text")
    String returnReason;

    /** Rating confirmed by the unit meeting (round 1 vote or re-rating); null until settled. */
    @Enumerated(EnumType.STRING)
    @Column(name = "unit_rating", length = 50)
    AnnualEvaluationRating unitRating;

    @Column(name = "unit_rating_note", columnDefinition = "text")
    String unitRatingNote;

    /** Nhận xét của lãnh đạo trực tiếp (Mẫu 01/02 mục III.2) — Trưởng khoa nhập sau khi họp xong. */
    @Column(name = "leader_comment", columnDefinition = "text")
    String leaderComment;

    // PHASE-15: Mẫu 01/02 mục IV — Nhà trường (cấp có thẩm quyền) đánh giá; null = theo mức đơn vị chốt
    @Enumerated(EnumType.STRING)
    @Column(name = "school_rating", length = 40)
    AnnualEvaluationRating schoolRating;

    @Column(name = "school_comment", columnDefinition = "text")
    String schoolComment;

    /** Lý do khi Nhà trường xếp loại khác mức đơn vị chốt. */
    @Column(name = "school_rating_note", columnDefinition = "text")
    String schoolRatingNote;

    /** Nhà trường đã xem hồ sơ (Mẫu 01/02, Mẫu 6). */
    @Column(name = "school_reviewed", nullable = false)
    @Builder.Default
    Boolean schoolReviewed = false;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "submitted_at")
    Date submittedAt;

    /** Thời điểm trưởng đơn vị duyệt hồ sơ (UNIT_APPROVED). */
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "approved_at")
    Date approvedAt;

    @Column(name = "approved_by")
    String approvedBy;

    /** Khóa lạc quan: hai thao tác đồng thời trên cùng hồ sơ (duyệt / trả về / nhận xét chi bộ / nộp lại) không ghi đè nhau. */
    @Version
    @Column(name = "version", columnDefinition = "bigint default 0 not null")
    @Builder.Default
    Long version = 0L;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    Date updatedAt;

    @Column(name = "created_by")
    String createdBy;

    @Column(name = "updated_by")
    String updatedBy;
}

