package fit.iuh.innovation.service.form.sdt;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.service.form.marker.MarkerValueValidator;
import fit.iuh.innovation.service.form.sdt.SdtInspector.Kind;
import fit.iuh.innovation.service.form.sdt.SdtInspector.SdtInfo;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import javax.imageio.ImageIO;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import static fit.iuh.innovation.service.form.sdt.DocxXml.*;

/**
 * Engine v3 document generation: fills content controls tagged {@code kltn:*} without touching anything else.
 * Run formatting of the control content is kept (the value inherits the font/size the template author chose).
 */
public interface SdtFillService {
    /** Unique wp:docPr ids across the whole package (Word refuses duplicates). */

    byte[] fill(byte[] compiled, List<MarkerFieldSchema> fields, Map<String, Object> input, boolean missingIsError, boolean removeControls);

    /** requireFilled=false: bản nháp — ô bắt buộc còn trống vẫn điền được (để trống trong file). */
    default byte[] fill(byte[] compiled, List<MarkerFieldSchema> fields, Map<String, Object> input, boolean missingIsError, boolean removeControls, boolean requireFilled) {
        return fill(compiled, fields, input, missingIsError, removeControls);
    }
}
