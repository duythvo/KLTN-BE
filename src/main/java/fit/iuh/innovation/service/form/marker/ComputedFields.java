package fit.iuh.innovation.service.form.marker;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import java.math.BigDecimal;
import java.util.*;

/**
 * Ô tự tính (bảng chấm điểm): "sum" = tổng các ô nguồn; "pick" = chọn 1 mức — chỉ một ô nguồn được
 * điền, giá trị là ô đó. Server luôn tính lại (giá trị client gửi cho ô tự tính bị bỏ qua). Cùng
 * quy tắc với KLTN-FE features/formTemplates/computed.ts.
 */
public final class ComputedFields {
    private ComputedFields() {}

    /**
     * Giá trị sau khi tính lại các ô tự tính, và các lỗi (vd. ô "chọn một mức" có nhiều ô nguồn
     * được điền).
     */
    public record Result(Map<String, Object> values, List<String> issues) {}

    /**
     * Tính lại mọi ô tự tính từ giá trị nhập (ô nguồn tự tính được tính trước); giá trị client gửi
     * cho ô tự tính bị ghi đè.
     */
    public static Result apply(List<MarkerFieldSchema> fields, Map<String, Object> input) {
        Map<String, Object> values = new LinkedHashMap<>(input == null ? Map.of() : input);
        List<String> issues = new ArrayList<>();
        if (fields == null || fields.stream().noneMatch(f -> f.compute() != null))
            return new Result(values, issues);
        Map<String, MarkerFieldSchema> byName = new HashMap<>();
        fields.forEach(f -> byName.put(f.name(), f));
        Set<String> done = new HashSet<>();
        for (var f : fields) compute(f, byName, values, issues, done);
        return new Result(values, issues);
    }

    private static void compute(
            MarkerFieldSchema f,
            Map<String, MarkerFieldSchema> byName,
            Map<String, Object> values,
            List<String> issues,
            Set<String> done) {
        if (f == null || f.compute() == null || !done.add(f.name())) return;
        for (var n : f.compute().of())
            compute(byName.get(n), byName, values, issues, done); // ô nguồn tự tính trước
        List<BigDecimal> filled = new ArrayList<>();
        for (var n : f.compute().of()) {
            var number = number(values.get(n));
            if (number != null) filled.add(number);
        }
        BigDecimal result;
        if ("pick".equals(f.compute().op())) {
            if (filled.size() > 1) issues.add(f.name() + ": " + f.label() + " — chỉ chọn một mức");
            result = filled.isEmpty() ? null : filled.getFirst();
        } else
            result =
                    filled.isEmpty()
                            ? null
                            : filled.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        if (result == null) values.remove(f.name());
        else values.put(f.name(), result.stripTrailingZeros().toPlainString());
    }

    static BigDecimal number(Object value) {
        if (value instanceof Number n) return new BigDecimal(n.toString());
        if (value instanceof String s && s.trim().matches("-?\\d+(\\.\\d+)?"))
            return new BigDecimal(s.trim());
        return null;
    }
}
