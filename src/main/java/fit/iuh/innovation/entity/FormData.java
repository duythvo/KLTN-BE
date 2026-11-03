package fit.iuh.innovation.entity;

import tools.jackson.databind.JsonNode;
import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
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
@Table(name = "form_data")
@EntityListeners(AuditingEntityListener.class)
public class FormData {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "form_data_id")
    String id;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb")
    JsonNode value;

    @ManyToOne
    @JoinColumn(name = "innovation_id")
    Innovation innovation;

    @ManyToOne
    @JoinColumn(name = "form_field_id")
    FormField formField;

    @ManyToOne
    @JoinColumn(name = "form_template_id")
    FormTemplate formTemplate;


}
