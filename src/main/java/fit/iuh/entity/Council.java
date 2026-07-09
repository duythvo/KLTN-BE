package fit.iuh.entity;

import fit.iuh.entity.enums.ReviewCouncilLevelEnum;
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
@Table(name = "councils")
@EntityListeners(AuditingEntityListener.class)
public class Council {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "council_id")
    String id;

    String name;

    @Column(name = "finish_at")
    Date finishAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_council_level")
    ReviewCouncilLevelEnum reviewCouncilLevelEnum;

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
