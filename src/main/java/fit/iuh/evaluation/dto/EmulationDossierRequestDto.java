package fit.iuh.evaluation.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.util.Date;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
public class EmulationDossierRequestDto {

    @NotBlank(message = "ID đợt đánh giá không được để trống")
    String periodId;

    @NotBlank(message = "ID đơn vị không được để trống")
    String departmentId;

    // Tờ trình 01
    String proposalNumber;
    /** "Thông tin bổ sung" của các mẫu đơn vị: {mã mẫu: {biến: giá trị}}; null = giữ nguyên. */
    java.util.Map<String, java.util.Map<String, Object>> extraValues;
    Date proposalDate;
    String unitTitleProposed;

    // Biên bản 02
    String meetingMinutesNumber;
    Date meetingDate;
    Integer attendeeCount;
    Integer absentCount;

    // Danh sách đề xuất cá nhân & tập thể
    List<EmulationNominationDto> nominations;

    // Giải trình nếu vượt trần hoặc < 7 LĐTT
    Boolean hasExceptionExplanation;
    String exceptionExplanationText;
    String exceptionAttachmentUrl;

    // Bản scan chữ ký xác nhận (Bộ 5 file)
    String scannedCollectiveReportUrl;
    String scannedProposalUrl;
    /** Chữ ký Trưởng đơn vị chọn khi nộp (Profile hoặc ký mới, data URL); trống = chữ ký Profile. */
    String leaderSignature;
    /** Dữ liệu chốt bộ hồ sơ gửi kèm lúc nộp (2026-11-28): server chốt ngay sau khi nộp, cùng request — không còn bước chốt riêng trên trình duyệt. */
    fit.iuh.evaluation.archive.DossierSnapshotService.Request snapshot;
    /** 3 file tổng hợp do server điền và lưu lúc nộp (2026-11-29); có thì thay cho các URL scan ở trên. */
    List<fit.iuh.evaluation.archive.DossierSummaryRenderer.Doc> summaryDocs;
    String scannedIndividualMinutesUrl;
    String scannedQualityMinutesUrl;
    String scannedMinutesUrl;
    String scannedSummaryListUrl;

    // Dữ liệu số hóa Báo cáo thành tích tập thể (Mẫu 04/05) & Lịch sử thi đua
    String collectiveReportJson;
}

