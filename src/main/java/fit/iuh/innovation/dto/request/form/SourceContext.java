package fit.iuh.innovation.dto.request.form;

import java.util.List;
import java.util.Map;

/**
 * Nơi biểu mẫu lấy dữ liệu nguồn. Biểu mẫu sáng kiến: đợt / khoa / sáng kiến. Biểu mẫu đánh giá
 * viên chức ("Dữ liệu hệ thống", phân hệ đã gỡ): kỳ / khoa / người (userId hoặc evaluationId) / hồ
 * sơ đơn vị. {@code innovationIds}: chỉ lấy các sáng kiến được chọn vào danh sách sáng kiến (vd.
 * Mẫu 3 — biên bản họp đơn vị); null / rỗng = lấy hết theo bộ lọc của biến.
 */
public record SourceContext(
        String innovationId,
        String roundId,
        String departmentId,
        Map<String, List<String>> rowBindings,
        String periodId,
        String userId,
        String evaluationId,
        String dossierId,
        List<String> innovationIds) {
    public SourceContext(
            String innovationId,
            String roundId,
            String departmentId,
            Map<String, List<String>> rowBindings,
            String periodId,
            String userId,
            String evaluationId,
            String dossierId) {
        this(
                innovationId,
                roundId,
                departmentId,
                rowBindings,
                periodId,
                userId,
                evaluationId,
                dossierId,
                null);
    }

    public SourceContext(
            String innovationId,
            String roundId,
            String departmentId,
            Map<String, List<String>> rowBindings) {
        this(innovationId, roundId, departmentId, rowBindings, null, null, null, null, null);
    }

    public SourceContext withInnovation(
            String innovationId,
            String roundId,
            String departmentId,
            Map<String, List<String>> rowBindings) {
        return new SourceContext(
                innovationId,
                roundId,
                departmentId,
                rowBindings,
                periodId,
                userId,
                evaluationId,
                dossierId,
                innovationIds);
    }
}
