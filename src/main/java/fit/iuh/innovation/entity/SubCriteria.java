package fit.iuh.innovation.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/** Mục con (chế độ SUM) hoặc mức đánh giá (chế độ LEVEL) của một tiêu chí. */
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

    @Builder.Default
    @Column(columnDefinition = "integer default 0")
    Integer sortOrder = 0;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @ManyToOne
    @JoinColumn(name = "scoring_criteria_id")
    ScoringCriteria scoringCriteria;
}
