package fit.iuh.innovation.entity;

import jakarta.persistence.*;
import java.util.Date;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import tools.jackson.databind.JsonNode;

/** Phiếu biểu quyết cấp Trường theo cơ chế cũ (Đồng ý / Không đồng ý) của một thành viên. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "reviews")
@EntityListeners(AuditingEntityListener.class)
public class Review {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "cotent", columnDefinition = "jsonb")
    private JsonNode content;

    @Column(name = "score_level")
    String scoreLevel;

    String comment;

    @Column(name = "created_at")
    Date createdAt;

    @Column(name = "update_at")
    Date updatedAt;

    @Column(name = "created_by")
    String createdBy;

    @Column(name = "updated_by")
    String updatedBy;

    @ManyToOne
    @JoinColumn(name = "innovation_id")
    Innovation innovation;

    @ManyToOne
    @JoinColumn(name = "council_member_id")
    CouncilMember councilMember;

    // decisionId (InitiativeDecision)
    // - khóa ngoại tới entity InitiativeDecision: trong sơ đồ không có entity này

}
