package fit.iuh.evaluation.entity;

import fit.iuh.evaluation.entity.enums.EmulationDossierStatus;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "ees_emulation_dossiers",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_ees_emul_dossier_period_dept", columnNames = {"period_id", "department_id"})
        },
        indexes = {
                @Index(name = "idx_ees_emul_dossier_period", columnList = "period_id"),
                @Index(name = "idx_ees_emul_dossier_dept", columnList = "department_id"),
                @Index(name = "idx_ees_emul_dossier_status", columnList = "status")
        }
)
@EntityListeners(AuditingEntityListener.class)
public class EmulationDossier {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "period_id", nullable = false)
    EvaluationPeriod period;

    @Column(name = "department_id", nullable = false, length = 36)
    String departmentId;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 32)
    @Builder.Default
    EmulationDossierStatus status = EmulationDossierStatus.DRAFT;

    // Tờ trình 01
    @Column(name = "proposal_number", length = 64)
    String proposalNumber;

    @Temporal(TemporalType.DATE)
    @Column(name = "proposal_date")
    Date proposalDate;

    @Column(name = "unit_title_proposed", length = 64)
    @Builder.Default
    String unitTitleProposed = "NONE";

    // Biên bản 02
    @Column(name = "meeting_minutes_number", length = 64)
    String meetingMinutesNumber;

    @Temporal(TemporalType.DATE)
    @Column(name = "meeting_date")
    Date meetingDate;

    @Column(name = "attendee_count")
    @Builder.Default
    Integer attendeeCount = 0;

    @Column(name = "absent_count")
    @Builder.Default
    Integer absentCount = 0;

    // Kiểm soát trần 15% CSTĐCS
    @Column(name = "total_eligible_ldtt", nullable = false)
    @Builder.Default
    Integer totalEligibleLdtt = 0;

    @Column(name = "cstdcs_quota", nullable = false)
    @Builder.Default
    Integer cstdcsQuota = 0;

    @Column(name = "cstdcs_nominated_count", nullable = false)
    @Builder.Default
    Integer cstdcsNominatedCount = 0;

    @Column(name = "is_ceiling_exceeded", nullable = false)
    @Builder.Default
    Boolean isCeilingExceeded = false;

    // Cơ chế Soft-block giải trình (< 7 LĐTT hoặc vượt trần)
    @Column(name = "has_exception_explanation", nullable = false)
    @Builder.Default
    Boolean hasExceptionExplanation = false;

    @Column(name = "exception_explanation_text", columnDefinition = "TEXT")
    String exceptionExplanationText;

    @Column(name = "exception_attachment_url", length = 512)
    String exceptionAttachmentUrl;

    // Bản scan chữ ký xác nhận (Bộ 5 file hồ sơ nộp cấp Trường)
    @Column(name = "scanned_collective_report_url", length = 512)
    String scannedCollectiveReportUrl;

    @Column(name = "scanned_proposal_url", length = 512)
    String scannedProposalUrl;

    @Column(name = "scanned_individual_minutes_url", length = 512)
    String scannedIndividualMinutesUrl;

    @Column(name = "scanned_quality_minutes_url", length = 512)
    String scannedQualityMinutesUrl;

    @Column(name = "scanned_minutes_url", length = 512)
    String scannedMinutesUrl;

    @Column(name = "scanned_summary_list_url", length = 512)
    String scannedSummaryListUrl;

    /** Bộ hồ sơ đã nộp lưu thành file (JSON: mã tài liệu -> object key), để đổi mẫu / dữ liệu sau này không làm đổi hồ sơ cũ. */
    @Column(name = "archived_files_json", columnDefinition = "text")
    String archivedFilesJson;

    /** "Thông tin bổ sung" của các mẫu đơn vị: {mã mẫu: {biến: giá trị}}. */
    @Column(name = "extra_values_json", columnDefinition = "text")
    String extraValuesJson;

    // Dữ liệu số hóa Báo cáo thành tích tập thể & Lịch sử thi đua (Mẫu 04/05)
    @Column(name = "collective_report_json", columnDefinition = "TEXT")
    String collectiveReportJson;

    /** Lịch bỏ phiếu bình xét online do Trưởng khoa đặt (UnitVoteSchedule dạng JSON); null = chưa đặt. */
    @Column(name = "vote_schedule_json", columnDefinition = "TEXT")
    String voteScheduleJson;

    // PHASE-14: thư ký cuộc họp (viên chức của đơn vị) ký biên bản bằng chữ ký Profile; trưởng đơn vị ký khi nộp
    @Column(name = "meeting_secretary_id", length = 36)
    String meetingSecretaryId;

    @Column(name = "minutes_sign_requested", nullable = false)
    @Builder.Default
    Boolean minutesSignRequested = false;

    /** Bản sao chữ ký lúc ký — đổi chữ ký Profile sau đó không ảnh hưởng hồ sơ. */
    @jakarta.persistence.Convert(converter = fit.iuh.shared.signature.SignatureImageConverter.class) // DB giữ khoá file, entity vẫn là data URL
    @Column(name = "secretary_signature", columnDefinition = "TEXT")
    String secretarySignature;

    @Column(name = "secretary_signed_at")
    Date secretarySignedAt;

    /** Nội dung biên bản lúc ký; khác nội dung hiện tại thì chữ ký không còn hiệu lực. */
    @Column(name = "secretary_signed_fingerprint", length = 512)
    String secretarySignedFingerprint;

    @Column(name = "secretary_reject_reason", columnDefinition = "TEXT")
    String secretaryRejectReason;

    @jakarta.persistence.Convert(converter = fit.iuh.shared.signature.SignatureImageConverter.class) // DB giữ khoá file, entity vẫn là data URL
    @Column(name = "leader_signature", columnDefinition = "TEXT")
    String leaderSignature;

    // Ý kiến phản hồi từ Hội đồng Trường
    @Column(name = "council_note", columnDefinition = "TEXT")
    String councilNote;

    /** PHASE-15: danh hiệu tập thể Nhà trường chốt (NONE / TITLE_LDTT_TT / TITLE_LDXS_TT) và lý do khi khác đề nghị. */
    @Column(name = "school_collective_title", length = 40)
    String schoolCollectiveTitle;

    @Column(name = "school_collective_note", columnDefinition = "TEXT")
    String schoolCollectiveNote;

    @OneToMany(mappedBy = "dossier", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    List<EmulationNomination> nominations = new ArrayList<>();

    // Khóa lạc quan chống race condition
    @Version
    @Column(name = "version", nullable = false)
    @Builder.Default
    Long version = 0L;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "submitted_at")
    Date submittedAt;

    @Column(name = "submitted_by", length = 36)
    String submittedBy;

    @CreatedDate
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "created_at", nullable = false, updatable = false)
    Date createdAt;

    @LastModifiedDate
    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "updated_at", nullable = false)
    Date updatedAt;

    @Column(name = "created_by", length = 36)
    String createdBy;

    @Column(name = "updated_by", length = 36)
    String updatedBy;
}

