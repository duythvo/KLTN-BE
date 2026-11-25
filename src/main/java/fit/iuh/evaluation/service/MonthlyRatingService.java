package fit.iuh.evaluation.service;

import fit.iuh.evaluation.dto.MonthlyRatingBatchDto;
import fit.iuh.evaluation.dto.MonthlyRatingImportResultDto;
import fit.iuh.evaluation.dto.MonthlyRatingRequestDto;
import fit.iuh.evaluation.dto.MonthlyRatingResponseDto;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.util.List;

public interface MonthlyRatingService {
    /**
     * Nạp điểm tháng từ Excel. Thư ký / Quản trị viên Khoa: tạo lô chờ TC-HC duyệt, chỉ cho cán bộ trong đơn vị mình.
     * Phòng TC-HC / quản trị: ban hành ngay cho toàn trường.
     */
    MonthlyRatingImportResultDto importRatingsFromExcel(MultipartFile file, String periodId, String createdBy);
    /** allowAfterFreeze: TC-HC xác nhận vẫn nạp sau khi danh sách bình xét đã chốt. */
    MonthlyRatingImportResultDto importRatingsFromExcel(MultipartFile file, String periodId, String createdBy, boolean allowAfterFreeze, boolean allowBlank);
    MonthlyRatingImportResultDto importRatingsStream(InputStream inputStream, String periodId, String createdBy);
    MonthlyRatingImportResultDto importRatingsStream(InputStream inputStream, String periodId, String createdBy, String sourceFileName);

    /** Điểm chính thức (đã ban hành). Thư ký / Quản trị viên Khoa chỉ thấy cán bộ trong đơn vị mình. */
    List<MonthlyRatingResponseDto> getRatingsByPeriodAndUser(String periodId, String userId);
    List<MonthlyRatingResponseDto> getRatingsByPeriod(String periodId);

    /** TC-HC sửa tay một điểm chính thức. */
    MonthlyRatingResponseDto saveRating(MonthlyRatingRequestDto request, String actorId);
    MonthlyRatingResponseDto saveRating(MonthlyRatingRequestDto request, String actorId, boolean allowAfterFreeze);

    // ---- Lô nạp điểm ----
    List<MonthlyRatingBatchDto> listBatches(String periodId);
    MonthlyRatingBatchDto getBatch(String batchId);
    MonthlyRatingBatchDto publishBatch(String batchId, String actorId);
    MonthlyRatingBatchDto publishBatch(String batchId, String actorId, boolean allowAfterFreeze);
    MonthlyRatingBatchDto rejectBatch(String batchId, String reason, String actorId);

    /** Lô nháp: xác nhận / bỏ xác nhận "không được đánh giá" cho người có tháng trống (userIds rỗng = tất cả). */
    MonthlyRatingBatchDto confirmMissing(String batchId, List<String> userIds, boolean confirmed, String actorId);
    /** Lô nháp → gửi TC-HC (mọi tháng trống phải được xác nhận; trước hạn nộp hồ sơ cá nhân). */
    MonthlyRatingBatchDto submitBatch(String batchId, String actorId);

    /** Trưởng khoa / trưởng đơn vị tiếp quản lô nháp của đơn vị. */
    MonthlyRatingBatchDto takeOverBatch(String batchId, String actorId);

    /** TC-HC sửa một ô (người, tháng) của lô trước khi ban hành; rating null = để trống. */
    MonthlyRatingBatchDto editBatchCell(String batchId, String userId, int month, fit.iuh.evaluation.engine.enums.MonthlyRatingGrade rating,
                                        fit.iuh.evaluation.engine.enums.DisciplineSeverity discipline, String disciplineDecision);

    /** TC-HC sửa kỷ luật của một cán bộ trong lô (gắn với tháng có xếp loại); level null = không kỷ luật. */
    MonthlyRatingBatchDto editBatchDiscipline(String batchId, String userId, int month,
                                              fit.iuh.evaluation.engine.enums.DisciplineSeverity level, String decision);

    /**
     * File mẫu điền sẵn danh sách cán bộ của người tải (thư ký / QTV khoa: đơn vị mình; TC-HC: toàn trường) trên nền mẫu chuẩn
     * {@code base} (giữ dòng tiêu đề + sheet hướng dẫn); cột tháng chỉ chọn A–D, cột kỷ luật chọn từ danh sách.
     */
    byte[] templateForCurrentUser(java.io.InputStream base);
}
