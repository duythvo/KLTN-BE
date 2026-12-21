package fit.iuh.innovation.service.form.sdt;

import static fit.iuh.innovation.service.form.sdt.DocxXml.*;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import java.util.*;

/**
 * Tạo văn bản engine v3: điền các content control có tag {@code kltn:*} mà không đụng tới phần
 * khác. Giữ định dạng run của nội dung control (giá trị nhận font/cỡ chữ tác giả biểu mẫu đã chọn).
 */
public interface SdtFillService {
    /** Id wp:docPr duy nhất trong cả gói (Word không chấp nhận id trùng). */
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
