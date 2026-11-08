package fit.iuh.innovation.service.form.marker;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import org.springframework.stereotype.Component;
import org.w3c.dom.Node;

import java.text.Normalizer;
import java.util.*;

@Component
public class MarkerTemplateValidator {
    public static final List<String> TYPES = List.of("text", "textarea", "date", "number", "currency", "tel", "email", "idNumber", "select", "radio", "checkbox", "signature", "table", "image", "file");
    private final DocxMarkerInspector inspector = new DocxMarkerInspector();

    public List<MarkerFieldSchema> validate(byte[] original, byte[] compiled, List<MarkerFieldSchema> fields) {
        inspector.inspect(original); // Validate packaging without changing the original bytes.
        var occurrences = inspector.inspect(compiled);
        List<MarkerFieldSchema> normalized = normalize(fields);
        Map<String, MarkerFieldSchema> byName = new LinkedHashMap<>();
        for (var field : normalized) byName.put(field.name(), field);
        List<String> issues = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (var occurrence : occurrences) {
            var field = byName.get(occurrence.name());
            if (field == null) { issues.add("Marker không có trong schema: " + occurrence.name()); continue; }
            seen.add(field.name());
            if (field.type().equals("table")) {
                if (occurrence.column() == null && !Set.of("tableStart", "tableEnd").contains(occurrence.kind())) issues.add("Marker bảng sai kiểu: " + field.name());
                if (occurrence.column() != null && field.columns().stream().noneMatch(c -> c.name().equals(occurrence.column()))) issues.add("Cột không có trong schema: " + field.name() + "." + occurrence.column());
            } else if (occurrence.column() != null || Set.of("tableStart", "tableEnd").contains(occurrence.kind())) issues.add("Marker yêu cầu kiểu table: " + field.name());
            else if (occurrence.kind().equals("signature") != Set.of("signature", "image").contains(field.type())) issues.add("Marker ảnh/chữ ký không khớp kiểu: " + field.name());
            else if (occurrence.kind().equals("date") && !field.type().equals("date")) issues.add("Marker ngày không khớp kiểu: " + field.name());
            else if (occurrence.kind().equals("check")) {
                if (!Set.of("checkbox", "radio", "select").contains(field.type())) issues.add("Marker lựa chọn không khớp kiểu: " + field.name());
                if (occurrence.option() != null && (field.optionKeys() == null || !field.optionKeys().contains(occurrence.option()))) issues.add("Lựa chọn không có trong schema: " + field.name() + ":" + occurrence.option());
                if (occurrence.option() == null && field.type().equals("radio")) issues.add("Marker radio thiếu mã lựa chọn: " + field.name());
            }
        }
        for (var field : normalized) {
            if (!seen.contains(field.name())) issues.add("Trường không có marker: " + field.name());
            var own = occurrences.stream().filter(o -> o.name().equals(field.name())).toList();
            if (field.type().equals("table")) validateTable(field, own, issues);
            if (field.type().equals("radio")) for (var option : field.optionKeys()) {
                if (own.stream().noneMatch(o -> option.equals(o.option()))) issues.add("Lựa chọn radio không có marker: " + field.name() + ":" + option);
            }
        }
        if (!issues.isEmpty()) throw new MarkerTemplateValidationException(issues.stream().distinct().toList());
        return normalized;
    }

    /** Field-level rules shared by engine v2 (markers) and v3 (content controls). */
    public List<MarkerFieldSchema> normalize(List<MarkerFieldSchema> fields) {
        if (fields == null || fields.isEmpty() || fields.size() > 500) fail("Schema phải có từ 1 đến 500 trường.");
        List<MarkerFieldSchema> normalized = fields.stream().map(f -> validateField(f, false)).toList();
        Set<String> names = new HashSet<>();
        for (var field : normalized) if (!names.add(field.name())) fail("Trùng tên biến: " + field.name());
        return normalized;
    }

    private MarkerFieldSchema validateField(MarkerFieldSchema f, boolean column) {
        if (f == null || f.name() == null || !f.name().matches("[A-Za-z_][A-Za-z0-9_]*")) fail("Tên trường không hợp lệ.");
        if (f.label() == null || f.label().isBlank() || f.label().length() > 2000) fail("Nhãn trường không hợp lệ: " + f.name());
        if (f.type() == null || !TYPES.contains(f.type())) fail("Kiểu trường không được hỗ trợ: " + f.name());
        if (f.confidence() == null || !Double.isFinite(f.confidence()) || f.confidence() < 0 || f.confidence() > 1) fail("Độ tin cậy phải nằm trong [0, 1]: " + f.name());
        if (column && Set.of("table", "signature").contains(f.type())) fail("Cột bảng chưa hỗ trợ kiểu " + f.type());
        List<MarkerFieldSchema> columns = null;
        if (f.type().equals("table")) {
            if (f.columns() == null || f.columns().isEmpty() || f.columns().size() > 100) fail("Bảng cần từ 1 đến 100 cột: " + f.name());
            columns = f.columns().stream().map(c -> validateField(c, true)).toList();
            if (columns.stream().map(MarkerFieldSchema::name).distinct().count() != columns.size()) fail("Trùng tên cột: " + f.name());
        } else if (f.columns() != null) fail("Chỉ trường table mới có columns: " + f.name());
        List<String> optionKeys = f.optionKeys();
        if (f.options() != null) {
            if (!Set.of("radio", "select", "checkbox").contains(f.type()) || f.options().isEmpty() || f.options().size() > 200
                    || f.options().stream().anyMatch(s -> s == null || s.isBlank()) || new HashSet<>(f.options()).size() != f.options().size()) fail("Danh sách lựa chọn không hợp lệ: " + f.name());
            if (optionKeys == null) optionKeys = optionKeys(f.options());
            if (optionKeys.size() != f.options().size() || optionKeys.stream().anyMatch(k -> k == null || !k.matches("[A-Za-z_][A-Za-z0-9_]*"))
                    || new HashSet<>(optionKeys).size() != optionKeys.size()) fail("Mã lựa chọn không hợp lệ: " + f.name());
        } else if (Set.of("radio", "select").contains(f.type()) || optionKeys != null) fail("Trường thiếu options: " + f.name());
        if (f.pattern() != null) {
            try { java.util.regex.Pattern.compile(f.pattern()); }
            catch (java.util.regex.PatternSyntaxException e) { fail("Mẫu kiểm tra không hợp lệ: " + f.name()); }
        }
        if (f.format() != null) {
            try {
                switch (f.type()) {
                    case "date" -> java.time.format.DateTimeFormatter.ofPattern(f.format());
                    case "number", "currency" -> new java.text.DecimalFormat(f.format());
                    default -> fail("Định dạng chỉ áp dụng cho ngày hoặc số: " + f.name());
                }
            } catch (IllegalArgumentException e) { fail("Định dạng không hợp lệ: " + f.name()); }
        }
        if (f.textStyle() != null) {
            if (Set.of("table","image","signature").contains(f.type())) fail("Chuẩn hóa chữ chỉ dùng cho giá trị văn bản: " + f.name());
            var style=f.textStyle();
            if (style.fontSizePt()!=null&&!Set.of(12,13).contains(style.fontSizePt())) fail("Cỡ chữ phải là 12 hoặc 13pt: " + f.name());
            if (style.lineSpacing()!=null&&(!Double.isFinite(style.lineSpacing())||style.lineSpacing()<1.15||style.lineSpacing()>1.3)) fail("Giãn dòng phải trong 1.15–1.3: " + f.name());
        }
        if (f.signature() != null) {
            if (!Set.of("signature", "image").contains(f.type())) fail("Chỉ trường ảnh/chữ ký mới có cấu hình kích thước: " + f.name());
            var signature = f.signature();
            if (signature.widthPt() != null && (!Double.isFinite(signature.widthPt()) || signature.widthPt() <= 0 || signature.widthPt() > 2000)) fail("Độ rộng chữ ký không hợp lệ: " + f.name());
            if (signature.align() != null && !Set.of("left", "center", "right").contains(signature.align())) fail("Căn lề chữ ký không hợp lệ: " + f.name());
        }
        validateSource(f);
        return new MarkerFieldSchema(f.name(), f.label(), f.type(), f.required(), f.options(), optionKeys, columns, f.pattern(), f.format(), f.signature(), f.confidence(), f.textStyle(),
                f.smartType(), f.smartType() == null ? null : f.userFieldKey());
    }

    /** Attributes the form can prefill from; mirrors KLTN-FE features/templateEditorV3/sources.ts. */
    static final Map<String, Set<String>> SOURCE_KEYS = Map.of(
            "user_data", Set.of("fullName", "email", "phoneNumber", "departmentName", "personalId"),
            "innovation_data", Set.of("innovationName"));

    private void validateSource(MarkerFieldSchema f) {
        if (f.smartType() == null) {
            if (f.userFieldKey() != null) fail("userFieldKey cần đi kèm smartType: " + f.name());
            return;
        }
        if (Set.of("table", "signature", "image", "file", "checkbox", "radio", "select").contains(f.type()))
            fail("Kiểu " + f.type() + " không lấy dữ liệu tự động được: " + f.name());
        switch (f.smartType()) {
            case "user_data", "innovation_data" -> {
                if (f.userFieldKey() == null || !SOURCE_KEYS.get(f.smartType()).contains(f.userFieldKey()))
                    fail("Thuộc tính dữ liệu không hợp lệ: " + f.name());
            }
            case "academic_year" -> { if (!Set.of("text", "textarea").contains(f.type())) fail("Năm học là trường văn bản: " + f.name()); }
            case "current_date" -> { if (!f.type().equals("date")) fail("Ngày hiện tại là trường ngày: " + f.name()); }
            default -> fail("Nguồn dữ liệu không được hỗ trợ: " + f.name());
        }
    }

    private void validateTable(MarkerFieldSchema field, List<DocxMarkerInspector.Occurrence> own, List<String> issues) {
        var starts = own.stream().filter(o -> o.kind().equals("tableStart")).toList();
        var ends = own.stream().filter(o -> o.kind().equals("tableEnd")).toList();
        if (starts.size() != 1 || ends.size() != 1) { issues.add("Bảng cần đúng một marker mở/đóng: " + field.name()); return; }
        var start = starts.getFirst();
        var end = ends.getFirst();
        if (start.row() == null || own.stream().anyMatch(o -> o.row() != start.row() || !o.part().equals(start.part()))) {
            issues.add("Marker bảng phải trong cùng một hàng mẫu: " + field.name()); return;
        }
        if (start.paragraph() == end.paragraph() ? start.offset() >= end.offset()
                : (start.paragraph().compareDocumentPosition(end.paragraph()) & Node.DOCUMENT_POSITION_FOLLOWING) == 0) issues.add("Marker đóng bảng đứng trước marker mở: " + field.name());
        if (start.row().getElementsByTagNameNS(DocxMarkerInspector.W, "tbl").getLength() > 0
                || start.row().getElementsByTagNameNS(DocxMarkerInspector.W, "vMerge").getLength() > 0) issues.add("Hàng mẫu chứa bảng lồng hoặc gộp dọc chưa được hỗ trợ: " + field.name());
        for (var c : field.columns()) if (own.stream().noneMatch(o -> c.name().equals(o.column()))) issues.add("Cột không có marker: " + field.name() + "." + c.name());
    }

    /** Must match frontend slug/uniqueName; persisted keys are authoritative after saving. */
    public static List<String> optionKeys(List<String> options) {
        List<String> result = new ArrayList<>();
        for (String option : options) {
            String base = Normalizer.normalize(option, Normalizer.Form.NFD).replaceAll("\\p{M}", "").replace('đ', 'd').replace('Đ', 'd')
                    .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_+|_+$", "");
            if (base.isEmpty()) base = "field";
            else if (Character.isDigit(base.charAt(0))) base = "field_" + base;
            base = base.substring(0, Math.min(64, base.length())).replaceAll("_+$", "");
            String key = base;
            int suffix = 2;
            while (result.contains(key)) {
                String end = "_" + suffix++;
                key = base.substring(0, Math.min(base.length(), 64 - end.length())).replaceAll("_+$", "") + end;
            }
            result.add(key);
        }
        return result;
    }
    private static void fail(String message) { throw new MarkerTemplateValidationException(message); }
}
