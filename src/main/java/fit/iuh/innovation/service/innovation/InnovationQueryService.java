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

    /** Sáng kiến được công nhận cấp Trường trong năm học mà cá nhân là tác giả chính hoặc đồng tác giả. */
    record ApprovedInnovation(String id, String name, String academicYear, String status, boolean mainAuthor) {}

    /**
     * Danh sách sáng kiến được công nhận cấp Trường (TRUONG_APPROVED / FINAL_APPROVED) trong năm học,
     * tính cả vai trò đồng tác giả (dùng xét CSTĐCS và điền sẵn Mẫu 6).
     */
    java.util.List<ApprovedInnovation> findApprovedInnovations(String userId, String academicYear);

    /**
     * Như {@link #findApprovedInnovations} cho nhiều định danh trong một truy vấn (UUID hoặc mã nhân sự).
     * Năm học so sau khi chuẩn hoá ("2026 - 2027" = "2026-2027"); đợt sáng kiến không ghi năm học thì suy từ ngày bắt đầu đợt
     * (01/08 năm đầu – 31/07 năm sau). Kết quả: định danh → sáng kiến của người đó.
     */
    java.util.Map<String, java.util.List<ApprovedInnovation>> findApprovedInnovationsFor(java.util.Collection<String> userKeys, String academicYear);
}

