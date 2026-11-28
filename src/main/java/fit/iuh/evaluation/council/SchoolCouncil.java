package fit.iuh.evaluation.council;

import jakarta.persistence.*;
import lombok.*;

import java.util.Date;
import java.util.LinkedHashSet;
import java.util.Set;

/** Hội đồng trường của một đợt (GĐ3 Công bố): TC-HC lập, thành viên chốt khi tạo. */
@Entity
@Table(name = "ees_school_councils")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SchoolCouncil {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(length = 36)
    private String id;

    @Column(name = "period_id", nullable = false, length = 36, unique = true)
    private String periodId;

    @Column(nullable = false, length = 255)
    private String name;

    @Column(name = "created_by", length = 100)
    private String createdBy;

    @Temporal(TemporalType.TIMESTAMP)
    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Date createdAt = new Date();

    /** users.user_id của thành viên. */
    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "ees_school_council_members", joinColumns = @JoinColumn(name = "council_id"))
    @Column(name = "user_id", length = 255)
    @Builder.Default
    private Set<String> memberIds = new LinkedHashSet<>();
}
