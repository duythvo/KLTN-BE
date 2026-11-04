package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.entity.enums.EmulationDecisionStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Date;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class EmulationDecisionResponseDto {
    String id;
    String periodId;
    String academicYear;
    String periodName;
    String decisionNumber;
    Date signDate;
    String signerName;
    String signerTitle;
    String documentUrl;
    String summary;
    Integer totalLdttCount;
    Integer totalCstdcsCount;
    Integer totalCollectiveCount;
    EmulationDecisionStatus status;
    Date issuedAt;
    Date createdAt;

    // Danh sách vinh danh chính thức đính kèm quyết định
    List<EmulationNominationDto> awardedIndividuals;
    List<EmulationNominationDto> awardedCollectives;
}
