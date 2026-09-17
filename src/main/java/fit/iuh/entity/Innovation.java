package fit.iuh.entity;

import fit.iuh.entity.enums.ActionType;
import fit.iuh.entity.enums.InnovationStatus;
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
@Table(name = "innovations")
@EntityListeners(AuditingEntityListener.class)
public class Innovation {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @Column(name = "innovation_name")
    String innovationName;

    @Enumerated(EnumType.STRING)
    InnovationStatus status;

    @Builder.Default
    boolean isScore = false;

    @Column(name = "created_by")
    String createdBy;

    @Column(name = "update_by")
    String updateBy;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    Date updatedAt;

    @Column(name = "academic_year")
    String academicYear;

    @Enumerated(EnumType.STRING)
    ActionType action;

    @OneToMany(mappedBy = "innovation", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<FormData> formData= new HashSet<>();

    @OneToMany(mappedBy = "innovation", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<Attachment> attachments= new HashSet<>();

    @OneToMany(mappedBy = "innovation", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<ReportInnovationDetail> reportDetails= new HashSet<>();

    @OneToMany(mappedBy = "innovation", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<DigitalSignature> digitalSignatures= new HashSet<>();

    @OneToMany(mappedBy = "innovation", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<CoInnovation> coInnovation= new HashSet<>();

    @OneToMany(mappedBy = "innovation", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<ReviewComment> reviewComments= new HashSet<>();

    @OneToMany(mappedBy = "innovation", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<ReviewScore> reviewScores= new HashSet<>();

    @OneToMany(mappedBy = "innovation", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<GeneratedDocument> generatedDocuments = new HashSet<>();

    @ManyToOne
    @JoinColumn(name = "innovation_round_id")
    InnovationRound innovationRound;

    @ManyToOne
    @JoinColumn(name = "user_id")
    User user;


}
