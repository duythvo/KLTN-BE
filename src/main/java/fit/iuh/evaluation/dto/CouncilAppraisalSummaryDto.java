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
public class CouncilAppraisalSummaryDto {
    String periodId;
    String academicYear;
    String periodName;

    // Tổng quan toàn trường
    Integer totalDepartments;
    Integer totalDossiersSubmitted;
    Integer totalEligibleLdttAllSchool;
    Integer schoolCstdcsCeiling; // 20% toàn trường
    Integer totalCstdcsNominatedAllSchool;
    Boolean isSchoolCeilingExceeded;

    // Danh sách chi tiết từng đơn vị
    List<DepartmentAppraisalItemDto> departments;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    @FieldDefaults(level = AccessLevel.PRIVATE)
    public static class DepartmentAppraisalItemDto {
        String departmentId;
        String departmentName;
        String dossierId;
        EmulationDossierStatus status;
        
        String proposalNumber;
        Date proposalDate;
        String meetingMinutesNumber;
        Date meetingDate;
        
        Integer totalEligibleLdtt;
        Integer cstdcsQuota; // 15% của đơn vị
        Integer cstdcsNominatedCount;
        Boolean isCeilingExceeded;
        
        Boolean hasExceptionExplanation;
        String exceptionExplanationText;
        String exceptionAttachmentUrl;
        
        String scannedProposalUrl;
        String scannedMinutesUrl;
        
        CouncilReviewResponseDto councilReview;
        List<EmulationNominationDto> nominations;
    }
}
