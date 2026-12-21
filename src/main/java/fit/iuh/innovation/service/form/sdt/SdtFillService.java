package fit.iuh.innovation.service.form.sdt;

import static fit.iuh.innovation.service.form.sdt.DocxXml.*;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import java.util.*;

/**
 * Engine v3 document generation: fills content controls tagged {@code kltn:*} without touching
 * anything else. Run formatting of the control content is kept (the value inherits the font/size
 * the template author chose).
 */
public interface SdtFillService {
    /** Unique wp:docPr ids across the whole package (Word refuses duplicates). */
    byte[] fill(
            byte[] compiled,
            List<MarkerFieldSchema> fields,
            Map<String, Object> input,
            boolean missingIsError,
            boolean removeControls);

    /** requireFilled=false: bản nháp — ô bắt buộc còn trống vẫn điền được (để trống trong file). */
    default byte[] fill(
            byte[] compiled,
            List<MarkerFieldSchema> fields,
            Map<String, Object> input,
            boolean missingIsError,
            boolean removeControls,
            boolean requireFilled) {
        return fill(compiled, fields, input, missingIsError, removeControls);
    }
}
