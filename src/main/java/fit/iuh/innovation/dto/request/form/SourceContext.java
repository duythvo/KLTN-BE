package fit.iuh.innovation.dto.request.form;

import java.util.List;
import java.util.Map;

/**
 * Where a form takes its source data from. Innovation templates: round / department / innovation.
 * Staff-evaluation templates ("Dữ liệu hệ thống"): period / department / person (userId or
 * evaluationId) / unit dossier. {@code innovationIds}: chỉ lấy các sáng kiến được chọn vào danh
 * sách sáng kiến (vd. Mẫu 3 — biên bản họp đơn vị); null / rỗng = lấy hết theo bộ lọc của biến.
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
