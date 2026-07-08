package fit.iuh.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.util.Date;
import java.util.Set;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "innovation_decision")
@EntityListeners(AuditingEntityListener.class)
public class InnovationDecision {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "innovation_decision_id")
    String id;

    @Column(name = "decision_number")
    String decisionNumber;

    @Column(name = "year_decision")
    Integer yearDecision;

    @ManyToOne
    @JoinColumn(name = "innovation_round_id")
    InnovationRound innovationRound;

    @OneToMany(mappedBy = "innovationDecision", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<Regulation> regulations;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    Date updatedAt;

    @Column(name = "created_by")
    String createdBy;
    @Column(name = "updated_by")
    String updatedBy;
}
