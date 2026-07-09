package fit.iuh.entity;

import fit.iuh.entity.enums.FieldTypeEnum;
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
@Table(name = "form_field")
@EntityListeners(AuditingEntityListener.class)
public class FormField {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "form_field_id")
    String id;

    String label;

    @Enumerated(EnumType.STRING)
    @Column(name = "field_type")
    FieldTypeEnum fieldType;

    Boolean required;

    @Column(name = "order_index")
    Integer orderIndex;
    @Column(name = "field_key")
    String fieldKey;

    @OneToMany(mappedBy = "formField", cascade = CascadeType.ALL)
    Set<FormData> formData= new HashSet<>();
    @ManyToOne
    @JoinColumn(name = "form_template_id")
    FormTemplate formTemplate;
}
