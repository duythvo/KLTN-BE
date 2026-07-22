package fit.iuh.entity;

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
@Table(name = "council_member")
@EntityListeners(AuditingEntityListener.class)
public class CouncilMember {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "council_member_id")
    String id;

    @ManyToOne
    @JoinColumn(name = "council_id")
    Council council;

    @ManyToOne
    @JoinColumn(name = "user_id")
    User user;

    @OneToMany(mappedBy = "councilMember", cascade = CascadeType.ALL, orphanRemoval = true)
    @Builder.Default
    Set<ReviewScore> reviewScores = new HashSet<>();

}
