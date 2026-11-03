package fit.iuh.innovation.entity;

import jakarta.persistence.*;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import tools.jackson.databind.JsonNode;

import java.util.Date;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "report_innovation_detail")
@EntityListeners(AuditingEntityListener.class)
public class ReportInnovationDetail {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    String id;

    @ManyToOne
    @JoinColumn(name = "report_id")
    Report report;

    @ManyToOne
    @JoinColumn(name = "innovation_id")
    Innovation innovation;

    @Column(name = "display_order")
    Integer displayOrder;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "data_fields", columnDefinition = "jsonb")
    JsonNode dataFields;


}
