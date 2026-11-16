package fit.iuh.innovation.dto.request.form;
import java.util.List;
import java.util.Map;
public record SourceContext(String innovationId, String roundId, String departmentId, Map<String,List<String>> rowBindings) {}
