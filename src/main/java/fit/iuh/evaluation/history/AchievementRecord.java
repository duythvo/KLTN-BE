package fit.iuh.evaluation.history;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;
import java.time.LocalDate;

/**
 * Một dòng lịch sử thi đua của một cá nhân hoặc một đơn vị trong một năm học:
 * mức xếp loại (RATING), danh hiệu thi đua (TITLE) hoặc hình thức khen thưởng (AWARD).
 * <p>
 * Đủ các cột Mẫu số 6 yêu cầu: Năm · Nội dung · Số, ngày quyết định · Cơ quan ban hành.
 * Dòng do cán bộ tự khai được lưu ngay (PENDING) và dùng để điền sẵn Mẫu 06; lãnh đạo đơn vị xác thực sau.
 */
@Entity
@Table(name = "ees_achievement_history", indexes = {
        @Index(name = "idx_achievement_history_user", columnList = "user_id, kind, academic_year"),
        @Index(name = "idx_achievement_history_unit", columnList = "department_id, kind, academic_year"),
        @Index(name = "idx_achievement_history_status", columnList = "status")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class AchievementRecord {
    public enum Kind { RATING, TITLE, AWARD }

    public enum SubjectType { PERSON, UNIT }

    /** SYSTEM: hệ thống tự ghi khi đợt đánh giá kết thúc (phase cấp trường). TCHC_IMPORT: TC-HC nhập. */
    public enum Source { SELF_DECLARED, TCHC_IMPORT, SYSTEM }

    public enum Status { PENDING, VERIFIED, REJECTED }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @Enumerated(EnumType.STRING)
    @Column(name = "subject_type", nullable = false, length = 10)
    @Builder.Default
    SubjectType subjectType = SubjectType.PERSON;

    /** Cá nhân (khi subjectType = PERSON). */
    @Column(name = "user_id")
    String userId;

    /** Đơn vị (khi subjectType = UNIT). */
    @Column(name = "department_id")
    String departmentId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    Kind kind;

    @Column(name = "academic_year", nullable = false, length = 9)
    String academicYear;

    @Enumerated(EnumType.STRING)
    @Column(length = 40)
    AchievementCode code;

    /** Nội dung hiển thị: nhãn của mã chuẩn, hoặc chữ tự do khi code = OTHER. */
    @Column(nullable = false, length = 500)
    String content;

    @Column(name = "decision_number", length = 200)
    String decisionNumber;

    @Column(name = "decision_date")
    LocalDate decisionDate;

    @Column(name = "issuing_authority", length = 255)
    String issuingAuthority;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    Source source = Source.SELF_DECLARED;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    @Builder.Default
    Status status = Status.PENDING;

    @Column(name = "reviewed_by")
    String reviewedBy;

    @Column(name = "reviewed_at")
    Instant reviewedAt;

    @Column(name = "review_note", length = 500)
    String reviewNote;

    @Column(name = "created_by")
    String createdBy;

    @Column(name = "created_at", nullable = false)
    Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    Instant updatedAt;

    /** Dòng do hệ thống ghi (ban hành quyết định) không tự đặt mốc thời gian: điền khi lưu lần đầu. */
    @PrePersist
    void fillTimestamps() {
        if (createdAt == null) createdAt = Instant.now();
        if (updatedAt == null) updatedAt = createdAt;
    }
}
