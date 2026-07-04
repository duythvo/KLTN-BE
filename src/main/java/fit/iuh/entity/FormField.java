package fit.iuh.entity;

import fit.iuh.entity.enums.FieldTypeEnum;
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
@Table(name = "form_field")
@EntityListeners(AuditingEntityListener.class)
public class FormField {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    String label;

    @Column(name = "field_type")
    FieldTypeEnum fieldType;

    Boolean required;

    Integer orderIndex;
    String fieldKey;
    @ManyToOne
    @JoinColumn(name = "id")
    FormTemplate formTemplate;
}
