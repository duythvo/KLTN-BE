package fit.iuh.evaluation.entity;

import fit.iuh.evaluation.entity.enums.CvFormType;
import fit.iuh.evaluation.security.EncryptedStringConverter;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.util.Date;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "ees_personal_cvs",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_personal_cv_evaluation", columnNames = {"evaluation_id"})
        },
        indexes = {
                @Index(name = "idx_personal_cv_user", columnList = "user_id")
        }
)
@EntityListeners(AuditingEntityListener.class)
public class PersonalCv {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "evaluation_id", nullable = false)
    PersonalEvaluation evaluation;

    @Column(name = "user_id", nullable = false)
    String userId;

    @Column(name = "academic_year", nullable = false, length = 50)
    String academicYear;

    @Enumerated(EnumType.STRING)
    @Column(name = "cv_type", nullable = false, length = 30)
    CvFormType cvType;

    @Column(name = "current_position")
    String currentPosition;

    @Column(name = "current_academic_rank", length = 100)
    String currentAcademicRank;

    @Column(name = "current_degree", length = 100)
    String currentDegree;

    // ── CÁC TRƯỜNG DỮ LIỆU CÁ NHÂN NHẠY CẢM MÃ HÓA AES-256-GCM (Nghị định 13/2023/NĐ-CP) ──

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "salary_grade_encrypted", length = 500)
    String salaryGrade;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "family_circumstance_encrypted", columnDefinition = "text")
    String familyCircumstance;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "health_status_encrypted", length = 500)
    String healthStatus;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "assets_and_income_encrypted", columnDefinition = "text")
    String assetsAndIncome;

    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "foreign_relations_encrypted", columnDefinition = "text")
    String foreignRelations;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    Date updatedAt;
}

