package fit.iuh.evaluation.dto;

import fit.iuh.evaluation.entity.enums.EmulationDossierStatus;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Date;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class EmulationDossierResponseDto {

    String id;
    String periodId;
    String academicYear;
    String periodName;
    String departmentId;
    String departmentName;
    EmulationDossierStatus status;

    // Tờ trình 01
    String proposalNumber;
    Date proposalDate;
    String unitTitleProposed;

    // Biên bản 02
    String meetingMinutesNumber;
    Date meetingDate;
    Integer attendeeCount;
    Integer absentCount;

    // Kiểm soát trần 15%
    Integer totalEligibleLdtt;
    Integer cstdcsQuota;
    Integer cstdcsNominatedCount;
    Boolean isCeilingExceeded;

    // Giải trình
    Boolean hasExceptionExplanation;
    String exceptionExplanationText;
    String exceptionAttachmentUrl;

    // Bản scan
    String scannedProposalUrl;
    String scannedQualityMinutesUrl;
    String scannedMinutesUrl;
    String councilNote;

    List<EmulationNominationDto> nominations;

    Long version;
    Date submittedAt;
    String submittedBy;
    Date createdAt;
    Date updatedAt;
}

