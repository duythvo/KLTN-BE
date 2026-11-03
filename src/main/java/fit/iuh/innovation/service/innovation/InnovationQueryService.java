package fit.iuh.innovation.service.innovation;

/**
 * Service công khai (Public Interface) để phân hệ Đánh giá - Thi đua (Evaluation/EES)
 * tra cứu thành tích sáng kiến của cán bộ làm điều kiện Chiến sĩ thi đua cơ sở.
 * Tuân thủ nguyên tắc Modular Monolith: không phụ thuộc trực tiếp vào Entity nội bộ.
 */
public interface InnovationQueryService {

    /**
     * Kiểm tra cá nhân có sáng kiến được công nhận cấp Trường trong năm học hay không.
     *
     * @param userId ID cá nhân
     * @param academicYear Năm học (ví dụ: "2026-2027")
     * @return true nếu có ít nhất 1 sáng kiến được công nhận
     */
    boolean hasApprovedInnovation(String userId, String academicYear);
}

