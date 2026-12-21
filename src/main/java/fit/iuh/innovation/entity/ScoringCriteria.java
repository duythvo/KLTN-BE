package fit.iuh.innovation.entity;

import jakarta.persistence.*;
import java.util.HashSet;
import java.util.Set;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/** Tiêu chí chấm (mục cha) của một bộ quy tắc. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "scoring_criteria")
@EntityListeners(AuditingEntityListener.class)
public class ScoringCriteria {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "scoring_criteria_id")
    String id;

    @Column(name = "name", columnDefinition = "TEXT")
    String name;

    @Column(name = "max_score")
    Integer maxScore;

    @Builder.Default
    @Column(length = 16)
    @org.hibernate.annotations.ColumnDefault("'SUM'")
    String scoringMode = "SUM";

    @Builder.Default
    @Column(columnDefinition = "integer default 0")
    Integer sortOrder = 0;

    @Builder.Default
    @OneToMany(mappedBy = "scoringCriteria", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<SubCriteria> subCriteria = new HashSet<>();

    @com.fasterxml.jackson.annotation.JsonIgnore
    @ManyToOne
    @JoinColumn(name = "innovation_decision_id")
    InnovationDecision innovationDecision;
}
