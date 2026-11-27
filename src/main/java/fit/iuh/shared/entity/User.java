package fit.iuh.shared.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDate;
import java.util.Date;
import java.util.Set;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "users",
        indexes = {
                @Index(name = "idx_users_personal_id", columnList = "personal_id"),
                @Index(name = "idx_users_email", columnList = "email")
        }
)
@EntityListeners(AuditingEntityListener.class)
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "user_id")
    String id;

    @Column(name = "personal_id", unique = true)
    String personalId;

    @Column(name = "full_name")
    String fullName;

    String email;

    @Column(name = "phone_number")
    String phoneNumber;

    String password;

    @Builder.Default
    @Column(nullable = false, columnDefinition = "boolean default false")
    boolean disabled = false;

    @Builder.Default
    @Column(nullable = false, columnDefinition = "bigint default 0")
    long tokenVersion = 0;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    Date updatedAt;

    @ManyToMany
    @JoinTable(
            name = "user_roles",
            joinColumns = @JoinColumn(name = "user_id", referencedColumnName = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_name", referencedColumnName = "name")
    )
    Set<Role> roles;

    @ManyToOne
    @JoinColumn(name = "department_id")
    Department department;

    @Column(name = "is_manager")
    @Builder.Default
    Boolean isManager = false;

    @Column(name = "is_party_member")
    @Builder.Default
    Boolean isPartyMember = false;

    @Column(name = "is_hazardous_job")
    @Builder.Default
    Boolean isHazardousJob = false;

    @Column(name = "party_cell_id")
    String partyCellId;

    @Column(name = "hire_date")
    LocalDate hireDate;

    @jakarta.persistence.Convert(converter = fit.iuh.shared.signature.SignatureImageConverter.class) // DB giữ khoá file, entity vẫn là data URL
    @Column(name = "signature_url", columnDefinition = "text")
    String signatureUrl;

    /** Thuộc diện đánh giá viên chức hằng năm (viên chức, người lao động); tài khoản hệ thống = false. */
    @Column(name = "is_evaluation_subject", columnDefinition = "boolean default true not null")
    @Builder.Default
    Boolean isEvaluationSubject = true;

    /** Vai trò cấp trường (TC-HC, Hội đồng TĐKT trường): không kê khai đánh giá, trừ khi kiêm Giảng viên (quyết định 2026-11-23). */
    public static final Set<String> SCHOOL_ONLY_ROLES = Set.of("ADMIN_TCHC", "TV_HOI_DONG_TRUONG", "CHU_TICH_HD_TRUONG", "HOI_DONG_THI_DUA_TRUONG");
    public static final String LECTURER_ROLE = "GIANG_VIEN";
    /** Vai trò viên chức kê khai: giảng viên (2026-11-27: bỏ chuyên viên / Mẫu 02 — phạm vi chỉ giảng viên). */
    public static final Set<String> STAFF_ROLES = Set.of(LECTURER_ROLE);
    /** Bí thư chi bộ: không kê khai, trừ khi admin cấp thêm GIANG_VIEN (quyết định 2026-11-27). */
    public static final String PARTY_SECRETARY_ROLE = "BI_THU_CHI_BO";

    /**
     * Thành viên của đơn vị (có điểm tháng, dự họp): tài khoản đang hoạt động và không bị tắt "thuộc diện đánh giá"
     * (tài khoản hệ thống). Không đọc roles — khác {@link #isEvaluatedStaff()} chỉ ở người không phải kê khai.
     */
    public boolean isUnitMember() {
        return !disabled && !Boolean.FALSE.equals(isEvaluationSubject);
    }

    /**
     * Cán bộ phải kê khai và được tính vào số liệu đơn vị: thành viên đơn vị, trừ người chỉ giữ vai trò cấp trường
     * và Bí thư chi bộ — trừ khi kiêm Giảng viên (đọc roles → gọi trong transaction hoặc với user đã nạp roles).
     */
    public boolean isEvaluatedStaff() {
        if (!isUnitMember()) return false;
        if (roles == null) return true;
        if (roles.stream().anyMatch(r -> STAFF_ROLES.contains(r.getName()))) return true;
        return roles.stream().noneMatch(r -> PARTY_SECRETARY_ROLE.equals(r.getName()) || SCHOOL_ONLY_ROLES.contains(r.getName()));
    }
}
