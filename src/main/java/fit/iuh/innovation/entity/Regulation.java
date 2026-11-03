package fit.iuh.innovation.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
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
@Table(name = "regulation")
@EntityListeners(AuditingEntityListener.class)
public class Regulation {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "regulation_id")
    String id;

    String title;

    @Column(name = "clause_number")
    String clauseNumber;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "content", columnDefinition = "jsonb")
    private JsonNode content;

//    @ManyToOne
//    @JoinColumn(name = "innovation_decision_id")
//    InnovationDecision innovationDecision;
}
