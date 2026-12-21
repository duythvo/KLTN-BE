package fit.iuh.innovation.service.form.marker;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/** Kiểm tra giá trị người dùng nhập theo schema trường (bắt buộc, định dạng, giới hạn). */
@Component
public class MarkerValueValidator {
    /** Kiểm tra đầy đủ (ô bắt buộc phải có giá trị). {@code missingIsError}: thiếu là lỗi. */
    public void validate(
            List<MarkerFieldSchema> fields, Map<String, Object> values, boolean missingIsError) {
        validate(fields, values, missingIsError, true);
    }

    /**
     * requireFilled=false: bản nháp — ô bắt buộc được để trống, các giá trị đã nhập vẫn phải đúng
     * định dạng.
     */
    public void validate(
            List<MarkerFieldSchema> fields,
            Map<String, Object> values,
            boolean missingIsError,
            boolean requireFilled) {
        List<String> issues = new ArrayList<>();
        validate(fields, values, missingIsError, requireFilled, "", issues);
        if (!issues.isEmpty()) throw new MarkerTemplateValidationException(issues);
    }

    private static String bound(Double v) {
        return v == null ? "…" : BigDecimal.valueOf(v).stripTrailingZeros().toPlainString();
    }

    /** Giá trị được coi là trống: null, chuỗi toàn khoảng trắng hoặc danh sách rỗng. */
    public static boolean empty(Object value) {
        return value == null
                || value instanceof String s && s.isBlank()
                || value instanceof Collection<?> list && list.isEmpty();
    }

    private void validate(
            List<MarkerFieldSchema> fields,
            Map<?, ?> values,
            boolean missingIsError,
            boolean requireFilled,
            String prefix,
            List<String> issues) {
        for (var field : fields) {
            Object value = values.get(field.name());
            String key = prefix + field.name();
            if (empty(value)) {
                // ô ký trưởng đơn vị (bước 2) trống cho tới khi đơn vị ký — không bắt tác giả điền
                if (fit.iuh.innovation.service.form.UnitSignatureService.isUnitSignature(field))
                    continue;
                if (requireFilled && Boolean.TRUE.equals(field.required()) || missingIsError)
                    issues.add(key + ": bắt buộc nhập");
                continue;
            }
            String text = String.valueOf(value);
            try {
                switch (field.type()) {
                    case "table", "repeat" -> {
                        if (!(value instanceof List<?> rows)) throw new IllegalArgumentException();
                        if ("repeat".equals(field.type())
                                && (rows.size() > 100
                                        || Boolean.FALSE.equals(field.repeatable())
                                                && rows.size() > 1))
                            throw new IllegalArgumentException();
                        for (int i = 0; i < rows.size(); i++) {
                            if (!(rows.get(i) instanceof Map<?, ?> row))
                                throw new IllegalArgumentException();
                            validate(
                                    field.columns(),
                                    row,
                                    missingIsError,
                                    requireFilled,
                                    key + "." + i + ".",
                                    issues);
                        }
                    }
                    case "checkbox" -> {
                        if (field.options() != null) {
                            if (!(value instanceof List<?> list)
                                    || list.stream()
                                            .anyMatch(
                                                    v ->
                                                            !field.options()
                                                                            .contains(
                                                                                    String.valueOf(
                                                                                            v))
                                                                    && !field.optionKeys()
                                                                            .contains(
                                                                                    String.valueOf(
                                                                                            v))))
                                throw new IllegalArgumentException();
                        } else if (!(value instanceof Boolean)
                                || Boolean.TRUE.equals(field.required())
                                        && !Boolean.TRUE.equals(value))
                            throw new IllegalArgumentException();
                    }
                    case "radio", "select" -> {
                        if (!(value instanceof String)
                                || !field.options().contains(text)
                                        && !field.optionKeys().contains(text))
                            throw new IllegalArgumentException();
                    }
                    case "date" -> {
                        if (!text.matches("\\d{4}-\\d{2}-\\d{2}"))
                            throw new IllegalArgumentException();
                        LocalDate.parse(text);
                    }
                    case "number", "currency" -> {
                        if (!text.matches("-?\\d+(\\.\\d+)?")) throw new IllegalArgumentException();
                        var number = new BigDecimal(text);
                        if (field.min() != null
                                        && number.compareTo(BigDecimal.valueOf(field.min())) < 0
                                || field.max() != null
                                        && number.compareTo(BigDecimal.valueOf(field.max())) > 0) {
                            issues.add(
                                    key
                                            + ": phải trong khoảng "
                                            + bound(field.min())
                                            + " – "
                                            + bound(field.max()));
                            continue;
                        }
                    }
                    case "idNumber" -> {
                        if (!(value instanceof String) || !text.matches("(?:\\d{9}|\\d{12})"))
                            throw new IllegalArgumentException();
                    }
                    case "email" -> {
                        if (!text.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))
                            throw new IllegalArgumentException();
                    }
                    case "tel" -> {
                        if (!(value instanceof String) || !text.matches("[+\\d ()-]{7,20}"))
                            throw new IllegalArgumentException();
                    }
                    case "signature", "image" -> {
                        if (!(value instanceof String)
                                || !text.matches("data:image/(png|jpeg);base64,[A-Za-z0-9+/=]+")
                                || text.length() > 6 * 1024 * 1024)
                            throw new IllegalArgumentException();
                    }
                    case "file" -> {
                        List<?> files = value instanceof List<?> list ? list : List.of(value);
                        for (Object item : files) {
                            if (!(item instanceof Map<?, ?> file)
                                    || !(file.get("fileKey") instanceof String fileKey)
                                    || fileKey.isBlank()
                                    || !(file.get("fileName") instanceof String fileName)
                                    || fileName.isBlank()) throw new IllegalArgumentException();
                        }
                    }
                    default -> {
                        if (!(value instanceof String)) throw new IllegalArgumentException();
                    }
                }
                if (field.pattern() != null
                        && !Pattern.compile(field.pattern()).matcher(text).find())
                    throw new IllegalArgumentException();
            } catch (RuntimeException error) {
                issues.add(key + ": giá trị không hợp lệ cho kiểu " + field.type());
            }
        }
    }
}
