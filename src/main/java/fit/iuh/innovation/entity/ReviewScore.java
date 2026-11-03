package fit.iuh.innovation.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import tools.jackson.databind.JsonNode;

import java.util.Date;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "review_score")
@EntityListeners(AuditingEntityListener.class)
public class ReviewScore {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "review_score_id")
    String id;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "cotent", columnDefinition = "jsonb")
    private JsonNode content;

    @Column(name = "score_level")
    String scoreLevel;
    @Column(name = "actual_score")
    Integer actualScore;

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
    @JoinColumn(name = "innovation_decision_id")
    InnovationDecision innovationDecision;

    @ManyToOne
    @JoinColumn(name = "council_member_id")
    CouncilMember councilMember;


}
