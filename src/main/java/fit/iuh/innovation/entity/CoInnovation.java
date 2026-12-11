package fit.iuh.innovation.entity;
import fit.iuh.shared.entity.User;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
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
@Table(name = "co_innovation")
@EntityListeners(AuditingEntityListener.class)
public class CoInnovation {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @ManyToOne
    @JoinColumn(name = "innovation_id")
    Innovation innovation;

    @ManyToOne
    @JoinColumn(name = "user_id")
    User user;

    @Column(name = "coInnovator_full_name")
    String coInnovatorFullName;

    @Column(name = "co_innovator_department_name")
    String coInnovatorDepartmentName;

    @Column(name = "contact_info")
    String contactInfo;

    /** Thứ tự người dùng nhập (0, 1, 2…) — bảng tác giả trong mẫu in theo đúng thứ tự này. null: dữ liệu cũ (xếp sau). */
    @Column(name = "sort_order")
    Integer sortOrder;

}
