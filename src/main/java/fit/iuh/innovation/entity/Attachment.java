package fit.iuh.innovation.entity;

import fit.iuh.innovation.entity.enums.FileTypeEnum;
import jakarta.persistence.*;
import java.util.Date;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/** File đính kèm của hồ sơ sáng kiến. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "attachments")
@EntityListeners(AuditingEntityListener.class)
public class Attachment {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @Column(name = "file_name")
    String fileName;

    @Enumerated(EnumType.STRING)
    @Column(name = "type")
    FileTypeEnum type;

    @Column(name = "path_url")
    String pathUrl;

    @Column(name = "file_size")
    Long fileSize;

    @LastModifiedDate
    @Column(name = "updated_at")
    Date updatedAt;

    @ManyToOne
    @JoinColumn(name = "innovation_id")
    Innovation innovation;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    Date createdAt;

    // File đính kèm
    @OneToOne
    @JoinColumn(name = "innovation_decision_id")
    private InnovationDecision innovationDecision;
}
