package fit.iuh.evaluation.template.sign;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/** Một văn bản điền từ biểu mẫu V3 đang đi qua luồng ký. Nội dung (values_json) đóng băng khi gửi. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "template_sign_requests")
public class SignRequest {
    public enum Status { SIGNING, RETURNED, COMPLETED, CANCELLED }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "sign_request_id")
    String id;

    @Column(name = "form_template_id", nullable = false)
    String templateId;

    @Column(name = "template_version_id", nullable = false)
    String versionId;

    @Column(nullable = false)
    String title;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "values_json", columnDefinition = "jsonb", nullable = false)
    String valuesJson;

    @org.hibernate.annotations.JdbcTypeCode(org.hibernate.type.SqlTypes.JSON)
    @Column(name = "context_json", columnDefinition = "jsonb")
    String contextJson;

    @Column(nullable = false, length = 64)
    String fingerprint;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    Status status;

    @Column(name = "current_step")
    Integer currentStep;

    @Column(name = "created_by", nullable = false, length = 36)
    String createdBy;

    @Column(name = "return_reason", length = 1000)
    String returnReason;

    @Column(name = "returned_by", length = 36)
    String returnedBy;

    @Version
    Long version;

    @Column(name = "created_at", nullable = false)
    @Builder.Default
    Instant createdAt = Instant.now();

    @Column(name = "updated_at")
    Instant updatedAt;

    @OneToMany(mappedBy = "request", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("step ASC, fieldName ASC")
    @Builder.Default
    List<SignStep> steps = new ArrayList<>();
}
