package fit.iuh.entity;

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
@Table(name = "reviews")
@EntityListeners(AuditingEntityListener.class)
public class Review {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "cotent", columnDefinition = "jsonb")
    private JsonNode content;

    String scoreLevel;
    String comment;
    Date createdAt;
    Date updatedAt;
    String createdBy;
    String updatedBy;

    @ManyToOne
    @JoinColumn(name = "innovation_id")
    Innovation innovation;

    @ManyToOne
    @JoinColumn(name = "council_member_id")
    CouncilMember councilMember;


    //decisionId (InitiativeDecision) - foreign key to InitiativeDecision entity : In diagram cant see this entity

}
