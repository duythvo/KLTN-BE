package fit.iuh.innovation.entity;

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
@Table(name = "innovation_decision")
@EntityListeners(AuditingEntityListener.class)
public class InnovationDecision {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "innovation_decision_id")
    String id;

    @Column(name = "decision_number")
    String decisionNumber;

    @Column(name = "title", columnDefinition = "TEXT")
    String title;

    @Column(name = "year_decision")
    Integer yearDecision;

    @Column(name = "issued_date")
    Date issuedDate;

    @Column(name = "content_guide", columnDefinition = "TEXT")
    String contentGuide;

    @Builder.Default
    @Column(nullable=false, columnDefinition="integer default 80")
    Integer passingScore = 80;
    @Builder.Default
    @Column(nullable=false, columnDefinition="boolean default false")
    boolean libraryTemplate = false;
    @Builder.Default
    @Column(nullable=false, columnDefinition="boolean default false")
    boolean defaultRule = false;
    @Builder.Default
    @Column(nullable=false, columnDefinition="boolean default false")
    boolean archived = false;
    String sourceDecisionId;

    /** File PDF quyết định đã ký (khóa trong FileStorageService); bản sao của đợt dùng chung file với quyết định nguồn. */
    @Column(name = "decision_file_path", length = 512)
    String decisionFilePath;

    @Column(name = "decision_file_name")
    String decisionFileName;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @Builder.Default
    @OneToMany(mappedBy = "innovationDecision", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<InnovationRound> innovationRounds= new HashSet<>();

//    @OneToMany(mappedBy = "innovationDecision", cascade = CascadeType.ALL, orphanRemoval = true)
//    Set<Regulation> regulations;


    @Builder.Default
    @OneToMany(mappedBy = "innovationDecision", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<ReviewScore> reviewScores= new HashSet<>();

    // InnovationDecision
    @OneToOne(mappedBy = "innovationDecision", cascade = CascadeType.ALL)
    Attachment attachment;

    @Builder.Default
    @OneToMany(mappedBy = "innovationDecision", cascade = CascadeType.ALL, orphanRemoval = true)
    @org.hibernate.annotations.BatchSize(size = 50)
    Set<ScoringCriteria> scoringCriteria= new HashSet<>();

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
