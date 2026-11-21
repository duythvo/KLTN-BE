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

    @Column(name = "signature_url", columnDefinition = "text")
    String signatureUrl;

    /** Thuộc diện đánh giá viên chức hằng năm (viên chức, người lao động); tài khoản hệ thống = false. */
    @Column(name = "is_evaluation_subject", columnDefinition = "boolean default true not null")
    @Builder.Default
    Boolean isEvaluationSubject = true;

    /** Cán bộ phải kê khai và được tính vào số liệu đơn vị: tài khoản đang hoạt động và thuộc diện đánh giá. */
    public boolean isEvaluatedStaff() {
        return !disabled && !Boolean.FALSE.equals(isEvaluationSubject);
    }
}
