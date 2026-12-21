package fit.iuh.innovation.service.innovation;

import java.util.*;

/**
 * Sáng kiến không chấm điểm (2026-12-15): QTV khoa duyệt / không duyệt thẳng, không qua hội đồng.
 * Duyệt → "Khoa duyệt": ký Mẫu 2 như bài thường, bỏ qua Hội đồng Trường, vào danh sách chờ công bố
 * của QLKH.
 */
public interface FacultyDecisionService {

    /** Số sáng kiến đã được quyết định. */
    record Result(int decided) {}

    /**
     * Quản trị khoa duyệt / không duyệt hàng loạt sáng kiến không chấm điểm của khoa mình (Admin
     * được mọi khoa).
     */
    Result decide(List<String> innovationIds, boolean approve);
}
