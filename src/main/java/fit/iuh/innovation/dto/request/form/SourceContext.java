package fit.iuh.innovation.dto.request.form;
import java.util.List;
import java.util.Map;
/**
 * Where a form takes its source data from. Innovation templates: round / department / innovation.
 * Staff-evaluation templates ("Dữ liệu hệ thống"): period / department / person (userId or evaluationId) / unit dossier.
 */
public record SourceContext(String innovationId, String roundId, String departmentId, Map<String,List<String>> rowBindings,
                            String periodId, String userId, String evaluationId, String dossierId) {
    public SourceContext(String innovationId, String roundId, String departmentId, Map<String,List<String>> rowBindings) {
        this(innovationId, roundId, departmentId, rowBindings, null, null, null, null);
    }
    public SourceContext withInnovation(String innovationId, String roundId, String departmentId, Map<String,List<String>> rowBindings) {
        return new SourceContext(innovationId, roundId, departmentId, rowBindings, periodId, userId, evaluationId, dossierId);
    }
}
