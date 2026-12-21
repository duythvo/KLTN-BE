package fit.iuh.shared.entity;

import jakarta.persistence.*;
import java.util.HashSet;
import java.util.Set;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/** Khoa / đơn vị (kèm trưởng đơn vị). */
@Entity
@AllArgsConstructor
@NoArgsConstructor
@Getter
@Setter
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
@Table(name = "departments")
@EntityListeners(AuditingEntityListener.class)
public class Department {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "department_id")
    private String id;

    @Column(name = "department_name")
    private String departmentName;

    @Column(name = "department_code")
    String departmentCode;

    /**
     * Trưởng đơn vị (users.user_id) — người duy nhất được tự rà soát và duyệt hồ sơ tự đánh giá của
     * chính mình.
     */
    @Column(name = "head_user_id")
    String headUserId;

    @OneToMany(mappedBy = "department", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    Set<User> users = new HashSet<>();
}
