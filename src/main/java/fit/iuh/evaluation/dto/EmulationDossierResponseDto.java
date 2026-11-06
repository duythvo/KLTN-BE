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

    // Bản scan (Bộ 5 file)
    String scannedCollectiveReportUrl;
    String scannedProposalUrl;
    String scannedIndividualMinutesUrl;
    String scannedQualityMinutesUrl;
    String scannedMinutesUrl;
    String scannedSummaryListUrl;

    // Dữ liệu số hóa Báo cáo thành tích tập thể (Mẫu 04/05) & Lịch sử thi đua
    String collectiveReportJson;

    String councilNote;

    List<EmulationNominationDto> nominations;

    Long version;
    Date submittedAt;
    String submittedBy;
    Date createdAt;
    Date updatedAt;
}

