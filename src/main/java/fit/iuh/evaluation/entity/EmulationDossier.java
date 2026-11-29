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

    @Column(name = "unit_title_proposed", length = 64)
    @Builder.Default
    String unitTitleProposed = "NONE";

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

    /**
     * Dữ liệu chỉ để điền / in văn bản (Tờ trình, biên bản) và khoá các file tải lên: {proposalNumber, proposalDate,
     * meetingMinutesNumber, meetingDate, attendeeCount, absentCount, exceptionAttachmentUrl, scanned...Url}.
     * Không có quy tắc nghiệp vụ nào lọc / truy vấn theo các giá trị này nên gom một cột; getter/setter giữ nguyên tên cũ.
     */
    @Column(name = "form_values_json", columnDefinition = "text")
    String formValuesJson;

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

    // ------------------------------------------------------------------ form_values_json

    private static final tools.jackson.databind.ObjectMapper FORM_JSON = new tools.jackson.databind.ObjectMapper();
    private static final java.time.ZoneId VN = java.time.ZoneId.of("Asia/Ho_Chi_Minh");

    private java.util.Map<String, Object> form() {
        if (formValuesJson == null || formValuesJson.isBlank()) return new java.util.LinkedHashMap<>();
        @SuppressWarnings("unchecked")
        java.util.Map<String, Object> m = FORM_JSON.readValue(formValuesJson, java.util.LinkedHashMap.class);
        return m;
    }

    private void form(String key, Object value) {
        var m = form();
        if (value == null) m.remove(key); else m.put(key, value);
        formValuesJson = m.isEmpty() ? null : FORM_JSON.writeValueAsString(m);
    }

    private String text(String key) { Object v = form().get(key); return v == null ? null : v.toString(); }

    private Integer number(String key, int fallback) { Object v = form().get(key); return v instanceof Number n ? n.intValue() : fallback; }

    private Date day(String key) {
        String v = text(key);
        return v == null ? null : Date.from(java.time.LocalDate.parse(v).atStartOfDay(VN).toInstant());
    }

    private void day(String key, Date value) { form(key, value == null ? null : value.toInstant().atZone(VN).toLocalDate().toString()); }

    public String getProposalNumber() { return text("proposalNumber"); }
    public void setProposalNumber(String v) { form("proposalNumber", v); }
    public Date getProposalDate() { return day("proposalDate"); }
    public void setProposalDate(Date v) { day("proposalDate", v); }
    public String getMeetingMinutesNumber() { return text("meetingMinutesNumber"); }
    public void setMeetingMinutesNumber(String v) { form("meetingMinutesNumber", v); }
    public Date getMeetingDate() { return day("meetingDate"); }
    public void setMeetingDate(Date v) { day("meetingDate", v); }
    public Integer getAttendeeCount() { return number("attendeeCount", 0); }
    public void setAttendeeCount(Integer v) { form("attendeeCount", v); }
    public Integer getAbsentCount() { return number("absentCount", 0); }
    public void setAbsentCount(Integer v) { form("absentCount", v); }
    public String getExceptionAttachmentUrl() { return text("exceptionAttachmentUrl"); }
    public void setExceptionAttachmentUrl(String v) { form("exceptionAttachmentUrl", v); }
    public String getScannedCollectiveReportUrl() { return text("scannedCollectiveReportUrl"); }
    public void setScannedCollectiveReportUrl(String v) { form("scannedCollectiveReportUrl", v); }
    public String getScannedProposalUrl() { return text("scannedProposalUrl"); }
    public void setScannedProposalUrl(String v) { form("scannedProposalUrl", v); }
    public String getScannedIndividualMinutesUrl() { return text("scannedIndividualMinutesUrl"); }
    public void setScannedIndividualMinutesUrl(String v) { form("scannedIndividualMinutesUrl", v); }
    public String getScannedQualityMinutesUrl() { return text("scannedQualityMinutesUrl"); }
    public void setScannedQualityMinutesUrl(String v) { form("scannedQualityMinutesUrl", v); }
    public String getScannedMinutesUrl() { return text("scannedMinutesUrl"); }
    public void setScannedMinutesUrl(String v) { form("scannedMinutesUrl", v); }
    public String getScannedSummaryListUrl() { return text("scannedSummaryListUrl"); }
    public void setScannedSummaryListUrl(String v) { form("scannedSummaryListUrl", v); }
}
