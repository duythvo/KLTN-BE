package fit.iuh.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.boot.jackson.autoconfigure.JacksonProperties;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import tools.jackson.databind.JsonNode;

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
@Table(name = "form_template")
@EntityListeners(AuditingEntityListener.class)
public class FormTemplate {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "formt_template_id")
    String id;

    String name;

    String description;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "template_content", columnDefinition = "jsonb")
    private JsonNode templateContent;

    @OneToMany(mappedBy = "formTemplate", cascade = CascadeType.ALL, orphanRemoval = true)
    Set<FormField> fields= new HashSet<>();

    @ManyToOne
    @JoinColumn(name = "innovation_round_id")
    InnovationRound innovationRound;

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
