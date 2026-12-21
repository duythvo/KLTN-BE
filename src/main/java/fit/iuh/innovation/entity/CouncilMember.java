package fit.iuh.innovation.entity;

import fit.iuh.innovation.entity.enums.CouncilRole;
import fit.iuh.shared.entity.User;
import jakarta.persistence.*;
import java.util.Date;
import java.util.HashSet;
import java.util.Set;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/** Thành viên của một hội đồng và vai trò trong hội đồng đó (Chủ tịch / Thư ký / Ủy viên). */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "council_member",
        uniqueConstraints = {
            // Một user chỉ xuất hiện 1 lần trong 1 hội đồng (chốt chặn cuối cho race condition)
            @UniqueConstraint(
                    name = "uk_council_member_user",
                    columnNames = {"council_id", "user_id"})
        },
        indexes = {
            @Index(name = "idx_council_member_user", columnList = "council_id, user_id"),
            // Tra cứu "hội đồng của tôi" theo user
            @Index(name = "idx_council_member_user_only", columnList = "user_id")
        })
@EntityListeners(AuditingEntityListener.class)
public class CouncilMember {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "council_member_id")
    String id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "council_id", nullable = false)
    Council council;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false)
    User user;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false)
    CouncilRole role;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    @OneToMany(mappedBy = "councilMember", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    Set<ReviewScore> reviewScores = new HashSet<>();
}
