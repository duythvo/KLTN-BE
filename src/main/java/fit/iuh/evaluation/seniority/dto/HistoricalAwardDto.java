package fit.iuh.evaluation.seniority.dto;

import fit.iuh.evaluation.seniority.entity.enums.AdvancedAwardType;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class HistoricalAwardDto {
    private String id;
    private String userId;
    private String personalId;
    private String academicYear;
    private AdvancedAwardType awardType;
    private String decisionNumber;
    private String decisionDate;
    private String awardedBy;
    private Boolean hasInitiative;
    private String initiativeName;
    private String initiativeLevel;
    private String notes;
}
