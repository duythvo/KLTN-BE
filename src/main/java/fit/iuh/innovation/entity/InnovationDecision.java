package fit.iuh.innovation.entity;

import jakarta.persistence.*;
import java.util.Date;
import java.util.HashSet;
import java.util.Set;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * Quyết định / bộ quy tắc chấm: thông tin văn bản, điểm đạt, ngưỡng lệch và bộ tiêu chí. Có thể là
 * mục thư viện hoặc bản sao riêng của một đợt.
 */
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
    @Column(nullable = false, columnDefinition = "integer default 80")
    Integer passingScore = 80;

    /**
     * Ngưỡng chấm lệch (điểm, thang 100): phiếu lệch khi |tổng − trung vị phiếu người khác| ≥
     * ngưỡng.
     */
    @Builder.Default
    @Column(name = "deviation_threshold", nullable = false, columnDefinition = "integer default 15")
    Integer deviationThreshold = 15;

    /** Ngưỡng lệch theo tiêu chí (% điểm tối đa của tiêu chí). */
    @Builder.Default
    @Column(
            name = "criterion_deviation_pct",
            nullable = false,
            columnDefinition = "integer default 40")
    Integer criterionDeviationPct = 40;

    @Builder.Default
    @Column(nullable = false, columnDefinition = "boolean default false")
    boolean libraryTemplate = false;

    @Builder.Default
    @Column(nullable = false, columnDefinition = "boolean default false")
    boolean defaultRule = false;

    @Builder.Default
    @Column(nullable = false, columnDefinition = "boolean default false")
    boolean archived = false;

    String sourceDecisionId;

    /**
     * File PDF quyết định đã ký (khóa trong FileStorageService); bản sao của đợt dùng chung file
     * với quyết định nguồn.
     */
    @Column(name = "decision_file_path", length = 512)
    String decisionFilePath;

    @Column(name = "decision_file_name")
    String decisionFileName;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @Builder.Default
    @OneToMany(mappedBy = "innovationDecision", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<InnovationRound> innovationRounds = new HashSet<>();

    @Builder.Default
    @OneToMany(mappedBy = "innovationDecision", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<ReviewScore> reviewScores = new HashSet<>();

    // InnovationDecision
    @OneToOne(mappedBy = "innovationDecision", cascade = CascadeType.ALL)
    Attachment attachment;

    @Builder.Default
    @OneToMany(mappedBy = "innovationDecision", cascade = CascadeType.ALL, orphanRemoval = true)
    @org.hibernate.annotations.BatchSize(size = 50)
    Set<ScoringCriteria> scoringCriteria = new HashSet<>();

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
