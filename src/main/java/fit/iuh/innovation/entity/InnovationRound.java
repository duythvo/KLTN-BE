package fit.iuh.innovation.entity;
import fit.iuh.innovation.entity.enums.InnovationRoundStatus;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.util.Date;
import java.util.HashSet;
import java.util.Set;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "innovation_rounds")
@EntityListeners(AuditingEntityListener.class)
public class InnovationRound {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    String name;

    @Column(name = "start_date")
    Date startDate;

    @Column(name = "end_date")
    Date endDate;

    @Column(name = "description", columnDefinition = "TEXT")
    String description;

    @Column(name = "acedamic_year")
    String acedamicYear;

    @Convert(converter = fit.iuh.innovation.entity.converter.InnovationRoundStatusConverter.class)
    @Column(name = "innovation_round_status")
    InnovationRoundStatus innovationRoundStatus;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @ManyToOne
    @JoinColumn(name = "innovation_decision_id")
    InnovationDecision innovationDecision;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @Builder.Default
    @OneToMany(mappedBy = "innovationRound", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<FormTemplate> formTemplates = new HashSet<>();

    @com.fasterxml.jackson.annotation.JsonIgnore
    @Builder.Default
    @OneToMany(mappedBy = "innovationRound", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<Innovation> innovations = new HashSet<>();

    @com.fasterxml.jackson.annotation.JsonIgnore
    @OneToMany(mappedBy = "innovationRound", cascade = CascadeType.ALL, orphanRemoval = true)
    @org.hibernate.annotations.BatchSize(size = 50)
    Set<InnovationPhase> innovationPhases = new HashSet<>();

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
