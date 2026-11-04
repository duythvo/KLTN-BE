package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.entity.enums.NominationType;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class EmulationNominationDto {

    String id;
    String userId;
    String userFullName;
    String personalId;
    NominationType nominationType;
    String awardTitle;
    Boolean isRecommended;
    Integer voteCount;
    Integer voteTotal;
    Double votePercentage;
    String note;
}

