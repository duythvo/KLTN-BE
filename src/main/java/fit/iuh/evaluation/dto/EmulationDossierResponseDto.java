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
    /** Ngày (không giờ): trả "yyyy-MM-dd" theo giờ VN — dạng UTC làm giao diện lùi 1 ngày mỗi lần lưu. */
    @com.fasterxml.jackson.annotation.JsonFormat(shape = com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd", timezone = "Asia/Ho_Chi_Minh")
    Date proposalDate;
    String unitTitleProposed;

    // Biên bản 02
    String meetingMinutesNumber;
    @com.fasterxml.jackson.annotation.JsonFormat(shape = com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd", timezone = "Asia/Ho_Chi_Minh")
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
    /** Bộ hồ sơ đã lưu lúc nộp: mã tài liệu (MAU_07, MAU_0102:<evaluationId>, MAU_06:…) -> object key. */
    java.util.Map<String, String> archivedFiles;
    /** Tài liệu đã chốt dữ liệu lúc Ký nộp (file tạo khi mở lần đầu): mã tài liệu như archivedFiles. */
    java.util.List<String> snapshotKeys;
    /** Chỉ có trong kết quả nộp / chốt: tài liệu chưa có mẫu V3 (trang tự lưu file). */
    java.util.List<String> snapshotSkipped;
    /** Chỉ có trong kết quả nộp / chốt: tài liệu không chốt được, kèm lý do và người xử lý. */
    java.util.List<fit.iuh.evaluation.archive.DossierSnapshotService.Failure> snapshotFailed;
    java.util.Map<String, java.util.Map<String, Object>> extraValues;

    // Dữ liệu số hóa Báo cáo thành tích tập thể (Mẫu 04/05) & Lịch sử thi đua
    String collectiveReportJson;

    String councilNote;
    // PHASE-14: chữ ký
    String leaderName;
    String leaderSignature;

    List<EmulationNominationDto> nominations;

    Long version;
    Date submittedAt;
    String submittedBy;
    Date createdAt;
    Date updatedAt;
}

