package fit.iuh.innovation.service.form.marker;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import java.text.Normalizer;
import java.util.*;
import org.springframework.stereotype.Component;

/**
 * Kiểm tra và chuẩn hóa schema trường của biểu mẫu: loại trường, khóa, nhãn, cột bảng, ô tự tính và
 * cấu hình nguồn dữ liệu.
 */
@Component
public class MarkerTemplateValidator {
    public static final List<String> TYPES =
            List.of(
                    "text",
                    "textarea",
                    "date",
                    "number",
                    "currency",
                    "tel",
                    "email",
                    "idNumber",
                    "select",
                    "radio",
                    "checkbox",
                    "signature",
                    "table",
                    "image",
                    "file",
                    "repeat");

    /**
     * Quy tắc cấp trường của schema biểu mẫu (v3: content control trong Word do
     * SdtTemplateValidator kiểm tra).
     */
    public List<MarkerFieldSchema> normalize(List<MarkerFieldSchema> fields) {
        if (fields == null || fields.isEmpty() || fields.size() > 500)
            fail("Schema phải có từ 1 đến 500 trường.");
        List<MarkerFieldSchema> normalized =
                fields.stream().map(f -> validateField(f, false)).toList();
        Set<String> names = new HashSet<>();
        for (var field : normalized)
            if (!names.add(field.name())) fail("Trùng tên biến: " + field.name());
        checkComputed(normalized);
        return normalized;
    }

    private MarkerFieldSchema validateField(MarkerFieldSchema f, boolean column) {
        if (f == null || f.name() == null || !f.name().matches("[A-Za-z_][A-Za-z0-9_]*"))
            fail("Tên trường không hợp lệ.");
        if (f.label() == null || f.label().isBlank() || f.label().length() > 2000)
            fail("Nhãn trường không hợp lệ: " + f.name());
        if (f.placeholder() != null && f.placeholder().length() > 2000)
            fail("Chú thích không được quá 2000 ký tự: " + f.name());
        if (f.type() == null || !TYPES.contains(f.type()))
            fail("Kiểu trường không được hỗ trợ: " + f.name());
        if (f.confidence() == null
                || !Double.isFinite(f.confidence())
                || f.confidence() < 0
                || f.confidence() > 1) fail("Độ tin cậy phải nằm trong [0, 1]: " + f.name());
        if (column && Set.of("table", "signature", "repeat").contains(f.type()))
            fail("Trường con chưa hỗ trợ kiểu " + f.type());
        List<MarkerFieldSchema> columns = null;
        if (f.type().equals("table")) {
            if (f.columns() == null || f.columns().isEmpty() || f.columns().size() > 100)
                fail("Bảng cần từ 1 đến 100 cột: " + f.name());
            columns = f.columns().stream().map(c -> validateField(c, true)).toList();
            if (columns.stream().map(MarkerFieldSchema::name).distinct().count() != columns.size())
                fail("Trùng tên cột: " + f.name());
        } else if (f.type().equals("repeat")) {
            if (f.columns() == null || f.columns().size() > 100)
                fail("Nhóm cần danh sách biến con, tối đa 100 biến: " + f.name());
            columns =
                    f.columns().stream()
                            .map(
                                    c -> {
                                        if (c != null
                                                && Set.of("table", "repeat").contains(c.type()))
                                            fail(
                                                    "Chưa hỗ trợ bảng hoặc nhóm lồng trong nhóm: "
                                                            + f.name());
                                        return validateField(c, false);
                                    })
                            .toList();
            if (columns.stream().map(MarkerFieldSchema::name).distinct().count() != columns.size())
                fail("Trùng tên biến con: " + f.name());
        } else if (f.columns() != null) fail("Chỉ bảng hoặc nhóm mới có biến con: " + f.name());
        List<String> optionKeys = f.optionKeys();
        if (f.options() != null) {
            if (!Set.of("radio", "select", "checkbox").contains(f.type())
                    || f.options().isEmpty()
                    || f.options().size() > 200
                    || f.options().stream().anyMatch(s -> s == null || s.isBlank())
                    || new HashSet<>(f.options()).size() != f.options().size())
                fail("Danh sách lựa chọn không hợp lệ: " + f.name());
            if (optionKeys == null) optionKeys = optionKeys(f.options());
            if (optionKeys.size() != f.options().size()
                    || optionKeys.stream()
                            .anyMatch(k -> k == null || !k.matches("[A-Za-z_][A-Za-z0-9_]*"))
                    || new HashSet<>(optionKeys).size() != optionKeys.size())
                fail("Mã lựa chọn không hợp lệ: " + f.name());
        } else if (Set.of("radio", "select").contains(f.type()) || optionKeys != null)
            fail("Trường thiếu options: " + f.name());
        if (f.pattern() != null) {
            try {
                java.util.regex.Pattern.compile(f.pattern());
            } catch (java.util.regex.PatternSyntaxException e) {
                fail("Mẫu kiểm tra không hợp lệ: " + f.name());
            }
        }
        if (f.format() != null) {
            try {
                switch (f.type()) {
                    case "date" -> java.time.format.DateTimeFormatter.ofPattern(f.format());
                    case "number", "currency" -> new java.text.DecimalFormat(f.format());
                    default -> fail("Định dạng chỉ áp dụng cho ngày hoặc số: " + f.name());
                }
            } catch (IllegalArgumentException e) {
                fail("Định dạng không hợp lệ: " + f.name());
            }
        }
        if (f.textStyle() != null) {
            if (Set.of("table", "repeat", "image", "signature").contains(f.type()))
                fail("Chuẩn hóa chữ chỉ dùng cho giá trị văn bản: " + f.name());
            var style = f.textStyle();
            if (style.fontSizePt() != null && !Set.of(12, 13).contains(style.fontSizePt()))
                fail("Cỡ chữ phải là 12 hoặc 13pt: " + f.name());
            if (style.lineSpacing() != null
                    && (!Double.isFinite(style.lineSpacing())
                            || style.lineSpacing() < 1.15
                            || style.lineSpacing() > 1.3))
                fail("Giãn dòng phải trong 1.15–1.3: " + f.name());
        }
        if (f.signature() != null) {
            if (!Set.of("signature", "image").contains(f.type()))
                fail("Chỉ trường ảnh/chữ ký mới có cấu hình kích thước: " + f.name());
            var signature = f.signature();
            if (signature.widthPt() != null
                    && (!Double.isFinite(signature.widthPt())
                            || signature.widthPt() <= 0
                            || signature.widthPt() > 2000))
                fail("Độ rộng chữ ký không hợp lệ: " + f.name());
            if (signature.align() != null
                    && !Set.of("left", "center", "right").contains(signature.align()))
                fail("Căn lề chữ ký không hợp lệ: " + f.name());
        }
        if (f.min() != null || f.max() != null) {
            if (!Set.of("number", "currency").contains(f.type()))
                fail("Giới hạn nhỏ nhất / lớn nhất chỉ dùng cho số hoặc tiền: " + f.name());
            if (f.min() != null && !Double.isFinite(f.min())
                    || f.max() != null && !Double.isFinite(f.max())
                    || f.min() != null && f.max() != null && f.min() > f.max())
                fail("Giới hạn số không hợp lệ: " + f.name());
        }
        if (f.preset() != null
                && (f.preset().length() > 64 || !f.preset().matches("[A-Za-z0-9_]+")))
            fail("Mã kiểm tra không hợp lệ: " + f.name());
        if (f.signer() != null) {
            var s = f.signer();
            if (!"signature".equals(f.type())) fail("Chỉ ô chữ ký mới có người ký: " + f.name());
            if (s.kind() == null || !SIGNER_KINDS.contains(s.kind()))
                fail("Kiểu người ký không hợp lệ: " + f.name());
            if (Set.of("UNIT_ROLE", "SCHOOL_ROLE").contains(s.kind())
                    && (s.role() == null || !s.role().matches("[A-Z][A-Z0-9_]{1,63}")))
                fail("Chọn role người ký: " + f.name());
            if (s.step() == null || s.step() < 1 || s.step() > 20)
                fail("Thứ tự ký phải từ 1 đến 20: " + f.name());
        }
        if (f.compute() != null) {
            var c = f.compute();
            if (!Set.of("number", "currency").contains(f.type()))
                fail("Ô tự tính phải là số: " + f.name());
            if (c.op() == null || !Set.of("sum", "pick").contains(c.op()))
                fail("Cách tính không hợp lệ: " + f.name());
            if (c.of() == null
                    || c.of().isEmpty()
                    || c.of().size() > 200
                    || c.of().contains(f.name())) fail("Ô tự tính cần các ô nguồn: " + f.name());
            if (f.source() != null || f.smartType() != null)
                fail("Ô tự tính không lấy dữ liệu nguồn: " + f.name());
        }
        if (f.fillStep() != null && (f.fillStep() < 1 || f.fillStep() > 20))
            fail("Bước điền phải từ 1 đến 20: " + f.name());
        if (f.fillStep() != null && f.compute() != null)
            fail("Ô tự tính không cần người điền: " + f.name());
        String section = f.section() == null || f.section().isBlank() ? null : f.section().strip();
        if (section != null && section.length() > 200)
            fail("Tên mục tối đa 200 ký tự: " + f.name());
        validateSource(f);
        return new MarkerFieldSchema(
                f.name(),
                f.label(),
                f.type(),
                f.required(),
                f.options(),
                optionKeys,
                columns,
                f.pattern(),
                f.format(),
                f.signature(),
                f.confidence(),
                f.textStyle(),
                f.smartType(),
                f.smartType() == null ? null : f.userFieldKey(),
                f.type().equals("repeat") ? !Boolean.FALSE.equals(f.repeatable()) : null,
                f.placeholder(),
                f.source(),
                f.min(),
                f.max(),
                f.preset(),
                f.signer(),
                f.compute(),
                f.fillStep(),
                section);
    }

    /** Ô tự tính: ô nguồn là ô số ở cấp ngoài cùng, không vòng lặp (tổng của tổng được). */
    private void checkComputed(List<MarkerFieldSchema> fields) {
        Map<String, MarkerFieldSchema> byName = new HashMap<>();
        fields.forEach(f -> byName.put(f.name(), f));
        for (var f : fields) {
            if (f.compute() == null) continue;
            for (var n : f.compute().of()) {
                var source = byName.get(n);
                if (source == null || !Set.of("number", "currency").contains(source.type()))
                    fail("Ô tự tính “" + f.label() + "” lấy từ ô không phải số: " + n);
            }
        }
        Set<String> done = new HashSet<>();
        for (var f : fields) visit(f, byName, new HashSet<>(), done);
    }

    private void visit(
            MarkerFieldSchema f,
            Map<String, MarkerFieldSchema> byName,
            Set<String> path,
            Set<String> done) {
        if (f == null || f.compute() == null || done.contains(f.name())) return;
        if (!path.add(f.name())) fail("Các ô tự tính tham chiếu vòng: " + f.name());
        for (var n : f.compute().of()) visit(byName.get(n), byName, path, done);
        path.remove(f.name());
        done.add(f.name());
    }

    public static final Set<String> SIGNER_KINDS =
            Set.of("CREATOR", "SUBJECT", "MEETING_SECRETARY", "UNIT_ROLE", "SCHOOL_ROLE", "PICK");

    /**
     * Các thuộc tính biểu mẫu có thể điền sẵn; cùng danh sách với KLTN-FE
     * features/templateEditorV3/sources.ts.
     */
    static final Map<String, Set<String>> SOURCE_KEYS =
            Map.of(
                    "user_data",
                            Set.of(
                                    "fullName",
                                    "email",
                                    "phoneNumber",
                                    "departmentName",
                                    "personalId"),
                    "innovation_data", Set.of("innovationName"));

    /**
     * Các cột của bảng điền từ danh sách tác giả của sáng kiến (kind "authors"); cùng quy tắc với
     * KLTN-FE SourceConfiguration.
     */
    public static final Set<String> AUTHOR_KEYS =
            Set.of(
                    "sequence",
                    "fullName",
                    "role",
                    "departmentName",
                    "email",
                    "phoneNumber",
                    "personalId",
                    "contactInfo");

    private void validateSource(MarkerFieldSchema f) {
        if (f.source() != null) {
            var source = f.source();
            if (f.smartType() != null
                    || source.kind() == null
                    || !Set.of(
                                    "innovation",
                                    "user",
                                    "reference",
                                    "score",
                                    "innovations",
                                    "system",
                                    "authors",
                                    "author")
                            .contains(source.kind()))
                fail("Nguồn dữ liệu không hợp lệ: " + f.name());
            if ("system".equals(source.kind())) {
                // danh mục nguồn (SystemSourceProvider.validate)
                // kiểm tra khóa, dạng dữ liệu trả về và tham số
                if (source.key() == null || !source.key().matches("[A-Za-z_][A-Za-z0-9_]{0,63}"))
                    fail("Chọn dữ liệu hệ thống: " + f.name());
                if (source.params() != null
                        && (source.params().size() > 20
                                || source.params().entrySet().stream()
                                        .anyMatch(
                                                e ->
                                                        e.getKey() == null
                                                                || !e.getKey()
                                                                        .matches(
                                                                                "[A-Za-z_][A-Za-z0-9_]{0,63}")
                                                                || e.getValue() == null
                                                                || e.getValue().length() > 200)))
                    fail("Tham số dữ liệu hệ thống không hợp lệ: " + f.name());
            } else if ("authors".equals(source.kind())) {
                if (!Set.of("table", "repeat").contains(f.type()))
                    fail("Danh sách tác giả cần bảng hoặc nhóm lặp.");
            } else if ("author".equals(source.kind())) {
                if (Set.of("table", "repeat").contains(f.type()))
                    fail("Thuộc tính tác giả dùng cho cột của bảng tác giả.");
                if (source.key() == null || !AUTHOR_KEYS.contains(source.key()))
                    fail("Thuộc tính tác giả không hợp lệ.");
            } else if ("innovations".equals(source.kind())) {
                if (!Set.of("table", "repeat").contains(f.type()))
                    fail("Danh sách sáng kiến cần bảng hoặc nhóm lặp.");
                if (source.statuses() != null
                        && (source.statuses().isEmpty()
                                || source.statuses().stream()
                                        .anyMatch(
                                                s -> {
                                                    try {
                                                        fit.iuh.innovation.entity.enums
                                                                .InnovationStatus.valueOf(s);
                                                        return false;
                                                    } catch (Exception e) {
                                                        return true;
                                                    }
                                                }))) fail("Bộ lọc trạng thái không hợp lệ.");
            } else {
                if (Set.of("table", "repeat").contains(f.type()))
                    fail("Chọn nguồn danh sách cho bảng/nhóm.");
                if ("reference".equals(source.kind())) {
                    if (source.templateId() == null
                            || source.templateId().isBlank()
                            || source.paths() == null
                            || source.paths().isEmpty()
                            || source.paths().size() > 100
                            || source.paths().stream()
                                    .anyMatch(
                                            k ->
                                                    k == null
                                                            || !k.matches(
                                                                    "[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?")))
                        fail("Tham chiếu cần mẫu nguồn và biến hợp lệ.");
                    if (source.displayFormat() != null) {
                        if (!Set.of("text", "textarea").contains(f.type())
                                || source.displayFormat().length() > 10000)
                            fail("Định dạng tham chiếu chỉ dùng cho văn bản, tối đa 10000 ký tự.");
                        var tokens =
                                java.util.regex.Pattern.compile("\\{([^{}]+)\\}")
                                        .matcher(source.displayFormat());
                        while (tokens.find())
                            if (!source.paths().contains(tokens.group(1)))
                                fail("Định dạng dùng biến chưa được chọn.");
                    } else if (source.paths().size() > 1
                            && !Set.of("text", "textarea").contains(f.type()))
                        fail("Nhiều biến tham chiếu cần đầu ra văn bản.");
                } else if ("user".equals(source.kind())) {
                    if (source.key() == null
                            || !SOURCE_KEYS.get("user_data").contains(source.key()))
                        fail("Thuộc tính người dùng không hợp lệ.");
                } else if ("innovation".equals(source.kind())) {
                    if (source.key() == null
                            || !Set.of(
                                            "innovationName",
                                            "isScore",
                                            "basicText",
                                            "status",
                                            "result",
                                            "authors",
                                            "authorsWithUnit",
                                            "authorsInline",
                                            "roundName",
                                            "authorName",
                                            "departmentName",
                                            "academicYear",
                                            "sequence")
                                    .contains(source.key()))
                        fail("Thuộc tính sáng kiến không hợp lệ.");
                } else if ("score".equals(source.kind())
                        && (source.key() == null
                                || !Set.of("total", "criterion", "summary").contains(source.key())))
                    fail("Nguồn điểm không hợp lệ.");
            }
            return;
        }
        if (f.smartType() == null) {
            if (f.userFieldKey() != null) fail("userFieldKey cần đi kèm smartType: " + f.name());
            return;
        }
        if (Set.of("table", "repeat", "signature", "image", "file", "checkbox", "radio", "select")
                .contains(f.type()))
            fail("Kiểu " + f.type() + " không lấy dữ liệu tự động được: " + f.name());
        switch (f.smartType()) {
            case "user_data", "innovation_data" -> {
                if (f.userFieldKey() == null
                        || !SOURCE_KEYS.get(f.smartType()).contains(f.userFieldKey()))
                    fail("Thuộc tính dữ liệu không hợp lệ: " + f.name());
            }
            case "academic_year" -> {
                if (!Set.of("text", "textarea").contains(f.type()))
                    fail("Năm học là trường văn bản: " + f.name());
            }
            case "current_date" -> {
                if (!f.type().equals("date")) fail("Ngày hiện tại là trường ngày: " + f.name());
            }
            default -> fail("Nguồn dữ liệu không được hỗ trợ: " + f.name());
        }
    }

    /** Phải khớp slug/uniqueName ở frontend; sau khi lưu, khóa đã lưu là chuẩn. */
    public static List<String> optionKeys(List<String> options) {
        List<String> result = new ArrayList<>();
        for (String option : options) {
            String base =
                    Normalizer.normalize(option, Normalizer.Form.NFD)
                            .replaceAll("\\p{M}", "")
                            .replace('đ', 'd')
                            .replace('Đ', 'd')
                            .toLowerCase(Locale.ROOT)
                            .replaceAll("[^a-z0-9]+", "_")
                            .replaceAll("^_+|_+$", "");
            if (base.isEmpty()) base = "field";
            else if (Character.isDigit(base.charAt(0))) base = "field_" + base;
            base = base.substring(0, Math.min(64, base.length())).replaceAll("_+$", "");
            String key = base;
            int suffix = 2;
            while (result.contains(key)) {
                String end = "_" + suffix++;
                key =
                        base.substring(0, Math.min(base.length(), 64 - end.length()))
                                        .replaceAll("_+$", "")
                                + end;
            }
            result.add(key);
        }
        return result;
    }

    private static void fail(String message) {
        throw new MarkerTemplateValidationException(message);
    }
}
