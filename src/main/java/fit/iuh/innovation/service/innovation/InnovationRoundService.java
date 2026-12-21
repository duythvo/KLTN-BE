package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.dto.request.innovation.InnovationRoundCreationRequest;
import fit.iuh.innovation.dto.response.InnovationOperationWindowResponse;
import fit.iuh.innovation.dto.response.InnovationRoundCreationResponse;
import fit.iuh.innovation.dto.response.InnovationRoundResponse;
import fit.iuh.shared.dto.response.PageResponse;
import org.springframework.data.domain.Pageable;

/**
 * Quản lý đợt sáng kiến: tạo, sửa, gia hạn, kích hoạt, chuyển giai đoạn và xóa.
 *
 * <p>Đợt luôn tạo ở trạng thái Nháp và chỉ sửa tự do khi còn Nháp; đợt Đang hoạt động chỉ được gia
 * hạn. Lịch giai đoạn (Nộp → Chấm Khoa → Chấm Trường → Công bố) được kiểm tra bởi {@link
 * InnovationSchedule}.
 */
public interface InnovationRoundService {
    /** Hôm nay đợt đang mở thao tác nào: nộp, chấm cấp Khoa, chấm cấp Trường, công bố. */
    InnovationOperationWindowResponse getOperationWindow(String innovationRoundId);

    /**
     * Tạo đợt mới ở trạng thái Nháp kèm giai đoạn và bộ quy tắc chấm (tiêu chí, điểm đạt, ngưỡng
     * lệch).
     *
     * <p>Kiểm tra: lịch giai đoạn hợp lệ, không trùng loại giai đoạn, ngày nộp trễ hợp lệ, không
     * trùng tên đợt trong cùng năm học, bộ tiêu chí đúng quy tắc.
     */
    InnovationRoundCreationResponse createInnovationRound(InnovationRoundCreationRequest request);

    /** Danh sách đợt có phân trang, lọc theo từ khóa, trạng thái, năm học, còn hoạt động. */
    PageResponse<InnovationRoundResponse> getAll(
            String keyword, String status, String year, Boolean active, Pageable pageable);

    /** Chi tiết đợt kèm giai đoạn, bộ tiêu chí và mục con. */
    InnovationRoundCreationResponse getInnovationRoundDetail(String innovationRoundId);

    /**
     * Xóa đợt khi chưa có hồ sơ nào được nộp: dọn bản nháp, gỡ hội đồng khỏi đợt, xóa file biểu
     * mẫu, giai đoạn và quyết định (nếu không đợt nào khác dùng chung).
     */
    void deleteInnovationRound(String innovationRoundId);

    /**
     * Sửa đợt: đợt Nháp sửa toàn bộ; đợt Đang hoạt động chỉ được gia hạn (lùi ngày kết thúc).
     *
     * <p>Không cho đổi giai đoạn chấm làm hội đồng đang hoạt động nằm ngoài giai đoạn.
     */
    InnovationRoundCreationResponse updateInnovationRound(
            String innovationRoundId, InnovationRoundCreationRequest request);

    /**
     * Kích hoạt đợt Nháp: kiểm tra lại lịch, bật các biểu mẫu của đợt rồi chuyển sang Đang hoạt
     * động.
     */
    InnovationRoundCreationResponse activateInnovationRound(String innovationRoundId);

    /** QLKH chuyển đợt sang giai đoạn kế tiếp ngay hôm nay. */
    InnovationRoundCreationResponse advancePhase(String innovationRoundId);

    /**
     * Mẫu 4 / Mẫu 5 (danh sách công bố) của đợt — sao chép từ thư viện nếu đợt chưa có. Trả id mẫu.
     */
    String announcementTemplate(String innovationRoundId, String templateType);
}
