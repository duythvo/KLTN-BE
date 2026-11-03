package fit.iuh.innovation.entity;
import fit.iuh.innovation.entity.enums.ReviewCouncilLevelEnum;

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
@Table(name = "review_comment")
@EntityListeners(AuditingEntityListener.class)
public class ReviewComment {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    String comment;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_council_level")
    ReviewCouncilLevelEnum reviewCouncilLevel;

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


    //decisionId (InitiativeDecision) - foreign key to InitiativeDecision entity : In diagram cant see this entity

}
