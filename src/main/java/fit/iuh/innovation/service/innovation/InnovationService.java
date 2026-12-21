package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.dto.request.innovation.InnovationCreateRequest;
import fit.iuh.innovation.dto.response.InnovationRoundResponse;
import fit.iuh.innovation.dto.response.innovation.InnovationResponse;
import fit.iuh.innovation.dto.response.innovation.InnovationStatisticsResponse;
import fit.iuh.shared.dto.response.PageResponse;
import org.springframework.data.domain.Pageable;

/**
 * Nghiệp vụ hồ sơ sáng kiến của tác giả và các danh sách tra cứu (Khoa, Trường, Phòng QLKH).
 *
 * <p>Vòng đời phía tác giả: tạo (nháp hoặc nộp ngay) → sửa → nộp. Nộp phải trong hạn nộp của đợt
 * (hoặc lịch riêng của khoa) và đã hoàn thành các biểu mẫu Mẫu 1 / Mẫu 2 đang bật của đợt.
 */
public interface InnovationService {
    /**
     * Tạo sáng kiến cho người đang đăng nhập: {@code action = SUBMIT} thì nộp luôn, còn lại lưu
     * nháp.
     *
     * <p>Bài nộp trễ khi khoa đã sang giai đoạn Chấm được tự đưa vào hội đồng Khoa đang mở.
     */
    InnovationResponse createInnovation(InnovationCreateRequest request);

    /** Tác giả nộp bản nháp (kiểm tra hạn nộp và các biểu mẫu bắt buộc). */
    InnovationResponse submitInnovation(String innovationId);

    /** Sáng kiến của người đang đăng nhập, lọc theo trạng thái và từ khóa. */
    PageResponse<InnovationResponse> getMyInnovations(
            Pageable pageable, String status, String keyword);

    /**
     * Sáng kiến của người đang đăng nhập, lọc thêm theo đợt và loại ({@code SCORE} / {@code
     * NO_SCORE}).
     */
    PageResponse<InnovationResponse> getMyInnovations(
            Pageable pageable, String status, String keyword, String roundId, String scoreType);

    /**
     * Chi tiết sáng kiến (kiểm tra quyền xem: tác giả, đồng tác giả, quản trị theo phạm vi, thành
     * viên hội đồng).
     */
    InnovationResponse getInnovationById(String innovationId);

    /**
     * Tác giả sửa hồ sơ: bản nháp, hoặc bài đã nộp chưa vào hội đồng và còn trong hạn nộp. Bài đã
     * nộp sửa xong vẫn ở trạng thái Đã nộp; danh sách đồng tác giả được cập nhật tại chỗ (giữ id
     * người ở lại).
     */
    InnovationResponse updateInnovation(String innovationId, InnovationCreateRequest request);

    /**
     * Người đang đăng nhập (tác giả) còn sửa được hồ sơ: bản nháp, hoặc đã nộp mà còn trong hạn
     * nộp.
     */
    boolean canEdit(String innovationId);

    /**
     * Id các bài đã nộp của người đang đăng nhập còn sửa được (còn hạn nộp, chưa gán hội đồng) — để
     * danh sách chỉ hiện nút Sửa đúng bài.
     */
    java.util.Set<String> editableSubmittedIds();

    /**
     * Thống kê toàn hệ thống: số sáng kiến theo trạng thái, theo nhóm Đạt / Không đạt / Đang xử lý,
     * và số bài mới theo tháng.
     */
    InnovationStatisticsResponse getStatistics();

    /**
     * Đợt duy nhất đang nhận hồ sơ cho người đang đăng nhập.
     *
     * @throws AppException {@code SUBMISSION_WINDOW_CLOSED} khi không có đợt nào, {@code
     *     INNOVATION_ROUND_AMBIGUOUS} khi có nhiều đợt (dùng {@link #getAcceptingRounds()})
     */
    InnovationRoundResponse checkInnovationRound();

    /**
     * Một tab của danh sách cấp Khoa (khoa của người xem) hoặc cấp Trường; không bao giờ gồm bản
     * nháp.
     */
    PageResponse<InnovationResponse> getStageInnovations(
            fit.iuh.innovation.service.innovation.InnovationListStage.Scope scope,
            String stage,
            Pageable pageable,
            String departmentId,
            String roundId,
            String status,
            String keyword);

    /** Số sáng kiến của từng tab trong danh sách cấp Khoa (khoa của người xem) hoặc cấp Trường. */
    java.util.Map<String, Long> getStageCounts(
            fit.iuh.innovation.service.innovation.InnovationListStage.Scope scope,
            String departmentId,
            String roundId);

    /** Các đợt đang nhận hồ sơ (nhiều đợt cùng mở thì tác giả chọn một). */
    java.util.List<InnovationRoundResponse> getAcceptingRounds();

    /**
     * Xóa sáng kiến: tác giả chỉ xóa bản nháp; Admin/QLKH xóa được bài Nháp/Đã nộp chưa vào hội
     * đồng.
     */
    void deleteInnovation(String innovationId);

    /**
     * Sáng kiến của khoa người đang đăng nhập (rỗng nếu chưa có khoa), lọc theo đợt, trạng thái, từ
     * khóa.
     */
    PageResponse<InnovationResponse> getDepartmentInnovations(
            Pageable pageable, String roundId, String status, String keyword);

    /** Sáng kiến toàn trường, lọc theo khoa, đợt, trạng thái, từ khóa. */
    PageResponse<InnovationResponse> getAllInnovations(
            Pageable pageable, String departmentId, String roundId, String status, String keyword);
}
