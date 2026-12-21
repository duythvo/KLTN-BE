package fit.iuh.innovation.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.util.Date;
import lombok.*;
import lombok.experimental.FieldDefaults;

/**
 * Quyết định công bố (công nhận) sáng kiến: một quyết định áp cho nhiều sáng kiến Trường đã duyệt
 * của một đợt.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "recognition_decision")
public class RecognitionDecision {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "innovation_round_id", nullable = false)
    InnovationRound innovationRound;

    @Column(name = "decision_number", nullable = false, length = 100)
    String decisionNumber;

    @Column(name = "issued_date", nullable = false)
    LocalDate issuedDate;

    @Column(name = "file_path", nullable = false, length = 512)
    String filePath;

    @Column(name = "file_name", nullable = false)
    String fileName;

    @Column(name = "created_by", length = 100)
    String createdBy;

    @Column(name = "created_at", nullable = false)
    Date createdAt;
}
