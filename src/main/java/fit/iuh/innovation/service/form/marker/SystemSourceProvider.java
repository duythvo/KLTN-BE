package fit.iuh.innovation.service.form.marker;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.dto.request.form.SourceContext;

import java.util.List;
import java.util.Map;

/**
 * Fields whose source kind is "system": data another module computes from the context (staff-evaluation period,
 * department, person…). Implemented by the evaluation module; the template engine only asks it.
 */
public interface SystemSourceProvider {
    /** Checks a field's catalog key, output shape and parameters when the template is saved. */
    void validate(MarkerFieldSchema field);

    /**
     * Values of the given system fields, by field name. A key the provider cannot compute (data the calling page sends)
     * is left out; a key it computes but finds empty maps to null.
     */
    Result resolve(List<MarkerFieldSchema> fields, SourceContext context);

    /** issues: path → message (missing context, a stage not reached yet…). */
    record Result(Map<String, Object> values, SourceContext context, Map<String, String> issues) {}
}
