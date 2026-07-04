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
@Table(name = "innovations")
@EntityListeners(AuditingEntityListener.class)
public class Innovation {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    String innovationName;

    InnovationStatus status;

    boolean isScore;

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

    String basicText;

    @OneToMany(mappedBy = "innovation", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<FormData> formData;

    @OneToMany(mappedBy = "innovation", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<Attachment> attachments;

    @OneToMany(mappedBy = "innovation", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<ReportInnovationDetail> reportDetails;

    @OneToMany(mappedBy = "innovation", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<Review> reviews;

    @ManyToOne
    @JoinColumn(name = "user_id")
    User user;
}
