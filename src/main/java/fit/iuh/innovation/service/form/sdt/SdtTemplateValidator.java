package fit.iuh.innovation.service.form.sdt;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.service.form.marker.MarkerTemplateValidator;
import fit.iuh.innovation.service.form.sdt.SdtInspector.Kind;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Engine v3: schema trường và các content control của DOCX đã biên dịch phải khớp một-một. */
@Component
@RequiredArgsConstructor
public class SdtTemplateValidator {
    private static final Set<String> CHOICE = Set.of("checkbox", "radio", "select");
    private final MarkerTemplateValidator fieldRules;
    private final SdtInspector inspector;

    /** Kiểm tra schema và DOCX đã biên dịch khớp nhau; trả về schema đã chuẩn hóa. */
    public List<MarkerFieldSchema> validate(
            byte[] original, byte[] compiled, List<MarkerFieldSchema> fields) {
        // kiểm tra đóng gói của file gốc vừa tải lên (null: dùng lại file cũ, đã kiểm khi lưu)
        if (original != null) DocxXml.open(original);
        var normalized = fieldRules.normalize(fields);
        var controls = inspector.inspect(compiled);
        List<String> issues = new ArrayList<>(inspector.problems(controls));
        Map<String, MarkerFieldSchema> byName = new LinkedHashMap<>();
        normalized.forEach(f -> byName.put(f.name(), f));
        Set<String> placed = new HashSet<>();

        for (var c : controls) {
            String groupKey = SdtInspector.groupKey(c.element());
            var group = groupKey == null ? null : byName.get(groupKey);
            var context = group == null ? byName : new LinkedHashMap<String, MarkerFieldSchema>();
            if (group != null && group.columns() != null)
                group.columns().forEach(f -> context.put(f.name(), f));
            String path = groupKey == null ? c.key() : groupKey + "." + c.key();
            switch (c.kind()) {
                case REPEAT -> {
                    var f = byName.get(c.key());
                    if (f == null || !f.type().equals("repeat"))
                        issues.add("Nhóm chưa có cấu hình: " + c.key());
                    else placed.add(f.name());
                }
                case SCALAR -> {
                    var f = context.get(c.key());
                    if (f == null) issues.add("Biến trong văn bản chưa có cấu hình: " + c.key());
                    else if (Set.of("table", "repeat").contains(f.type()))
                        issues.add("Biến nhóm/bảng phải bao quanh khối mẫu: " + c.key());
                    else if (f.type().equals("radio")
                            || f.type().equals("checkbox") && f.options() != null)
                        issues.add("Biến lựa chọn cần một ô cho từng lựa chọn: " + c.key());
                    else placed.add(path);
                }
                case OPTION -> {
                    var f = context.get(c.key());
                    if (f == null) issues.add("Lựa chọn không có cấu hình: " + c.tag());
                    else if (!CHOICE.contains(f.type())
                            || f.optionKeys() == null
                            || !f.optionKeys().contains(c.option()))
                        issues.add("Lựa chọn không có trong schema: " + c.key() + ":" + c.option());
                    else placed.add(path);
                }
                case TABLE -> {
                    if (groupKey != null)
                        issues.add("Chưa hỗ trợ bảng dữ liệu bên trong nhóm lặp lại: " + groupKey);
                    var f = byName.get(c.tableKey());
                    if (f == null || !f.type().equals("table"))
                        issues.add("Bảng chưa có cấu hình: " + c.tableKey());
                    else placed.add(f.name());
                }
                case COLUMN -> {
                    var f = byName.get(c.tableKey());
                    if (f != null
                            && f.type().equals("table")
                            && f.columns().stream().noneMatch(col -> col.name().equals(c.column())))
                        issues.add("Cột không có trong schema: " + c.tableKey() + "." + c.column());
                }
            }
        }
        for (var f : normalized) {
            if (!placed.contains(f.name()))
                issues.add("Trường chưa được đặt vào văn bản: " + f.name());
            if (f.type().equals("repeat"))
                for (var item : f.columns()) {
                    if (!placed.contains(f.name() + "." + item.name()))
                        issues.add("Biến con chưa có trong nhóm: " + f.name() + "." + item.name());
                    if ((item.type().equals("radio")
                                    || item.type().equals("checkbox") && item.options() != null)
                            && item.optionKeys() != null)
                        for (var key : item.optionKeys())
                            if (controls.stream()
                                    .noneMatch(
                                            c ->
                                                    c.kind() == Kind.OPTION
                                                            && f.name()
                                                                    .equals(
                                                                            SdtInspector.groupKey(
                                                                                    c.element()))
                                                            && item.name().equals(c.key())
                                                            && key.equals(c.option())))
                                issues.add(
                                        "Lựa chọn chưa có trong nhóm: "
                                                + f.name()
                                                + "."
                                                + item.name()
                                                + ":"
                                                + key);
                }
            if (f.type().equals("table"))
                for (var col : f.columns())
                    if (controls.stream()
                            .noneMatch(
                                    c ->
                                            c.kind() == Kind.COLUMN
                                                    && c.tableKey().equals(f.name())
                                                    && c.column().equals(col.name())))
                        issues.add("Cột chưa có ô trong dòng mẫu: " + f.name() + "." + col.name());
            if ((f.type().equals("radio") || f.type().equals("checkbox") && f.options() != null)
                    && f.optionKeys() != null)
                for (var key : f.optionKeys())
                    if (controls.stream()
                            .noneMatch(
                                    c ->
                                            c.kind() == Kind.OPTION
                                                    && SdtInspector.groupKey(c.element()) == null
                                                    && c.key().equals(f.name())
                                                    && key.equals(c.option())))
                        issues.add("Lựa chọn chưa có ô đánh dấu: " + f.name() + ":" + key);
        }
        if (!issues.isEmpty())
            throw new MarkerTemplateValidationException(issues.stream().distinct().toList());
        return normalized;
    }
}
