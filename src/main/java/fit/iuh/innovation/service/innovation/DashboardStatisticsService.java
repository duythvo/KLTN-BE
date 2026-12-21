package fit.iuh.innovation.service.innovation;

import fit.iuh.innovation.dto.response.innovation.*;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.*;
import fit.iuh.innovation.repository.council.*;
import fit.iuh.shared.exception.*;
import java.util.*;

/**
 * Số liệu trang Thống kê theo phạm vi: {@code GLOBAL} (Admin / QLKH), {@code FACULTY} (khoa của
 * người xem) hoặc {@code PERSONAL} (sáng kiến của chính mình). Không truyền phạm vi thì lấy phạm vi
 * rộng nhất người xem có.
 */
public interface DashboardStatisticsService {
    /**
     * Số liệu tổng hợp theo giai đoạn / trạng thái, theo tháng, và kết quả tạm của bài đang chấm.
     *
     * @throws AppException {@code UNAUTHORIZED} khi chọn phạm vi vượt quyền
     */
    DashboardStatisticsResponse statistics(String roundId, String departmentId, String scope);

    /**
     * Danh sách sáng kiến phía sau một ô số liệu (theo giai đoạn {@code stage}), cùng quy tắc phạm
     * vi.
     */
    fit.iuh.shared.dto.response.PageResponse<InnovationResponse> records(
            String roundId,
            String departmentId,
            String requestedScope,
            String stage,
            String keyword,
            org.springframework.data.domain.Pageable pageable);
}
