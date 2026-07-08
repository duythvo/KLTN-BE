package fit.iuh.entity;

import fit.iuh.entity.enums.InnovationStatus;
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

    @Enumerated(EnumType.STRING)
    @Column(name = "innovation_status")
    InnovationStatus innovationStatus;


    @ManyToOne
    @JoinColumn(name = "council_id")
    Council council;

    @OneToMany(mappedBy = "innovationRound", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<InnovationDecision> decisions;

    @OneToMany(mappedBy = "innovationRound", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<FormTemplate> formTemplates;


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
