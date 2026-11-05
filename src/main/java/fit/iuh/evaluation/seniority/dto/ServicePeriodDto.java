package fit.iuh.evaluation.seniority.dto;

import fit.iuh.evaluation.seniority.entity.enums.ServicePeriodType;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ServicePeriodDto {
    private String id;
    private String userId;
    private String personalId;
    private String organizationName;
    private String departmentName;
    private String positionTitle;
    private String startDate;
    private String endDate;
    private ServicePeriodType periodType;
    private Boolean isHazardous;
    private String notes;
}
