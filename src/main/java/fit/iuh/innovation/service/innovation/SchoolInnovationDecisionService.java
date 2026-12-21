package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.dto.request.innovation.SchoolDecisionRequest;
import fit.iuh.innovation.dto.response.innovation.InnovationResponse;
import fit.iuh.shared.dto.response.PageResponse;
import org.springframework.data.domain.Pageable;

/** Duyệt trực tiếp cấp Trường (không qua hội đồng) — đã dừng, chỉ còn danh sách chờ để tra cứu. */
public interface SchoolInnovationDecisionService {
    /** Sáng kiến đã đạt cấp Khoa đang chờ cấp Trường, lọc theo đợt, khoa, từ khóa. */
    PageResponse<InnovationResponse> pending(
            String roundId, String departmentId, String keyword, Pageable pageable);

    /** Không còn dùng: luôn báo lỗi (kết quả Trường do hội đồng Trường quyết định). */
    InnovationResponse decide(String id, SchoolDecisionRequest request);
}
