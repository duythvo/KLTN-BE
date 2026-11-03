package fit.iuh.innovation.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "sub_criteria")
@EntityListeners(AuditingEntityListener.class)
public class SubCriteria {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "sub_criteria_id")
    String id;
    @Column(name = "name", columnDefinition = "TEXT")
    String name;
    @Column(name = "max_score")
    Integer maxScore;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @ManyToOne(cascade = CascadeType.ALL)
    @JoinColumn(name = "scoring_criteria_id")
    ScoringCriteria scoringCriteria;
}
