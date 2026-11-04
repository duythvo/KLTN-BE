package fit.iuh.evaluation.dto;

import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Date;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class PaperBallotResultDto {
    String id;
    String periodId;
    String nominationId;
    String userId;
    String departmentId;
    String departmentName;
    String nomineeName;
    String awardTitle;
    Integer totalVotes;
    Integer agreeVotes;
    Integer disagreeVotes;
    Double voteRatio;
    Boolean isPassed;
    String ballotScanUrl;
    Date meetingDate;
    String note;
    Date createdAt;
}

