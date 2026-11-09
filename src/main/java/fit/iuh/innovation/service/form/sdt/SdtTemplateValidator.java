package fit.iuh.innovation.service.form.sdt;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.service.form.marker.MarkerTemplateValidator;
import fit.iuh.innovation.service.form.sdt.SdtInspector.Kind;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.*;

/**
 * Engine v3: the field schema and the content controls of the compiled DOCX must match one-to-one.
 */
@Component
@RequiredArgsConstructor
public class SdtTemplateValidator {
    private static final Set<String> CHOICE = Set.of("checkbox", "radio", "select");
    private final MarkerTemplateValidator fieldRules;
    private final SdtInspector inspector;

    public List<MarkerFieldSchema> validate(byte[] original, byte[] compiled, List<MarkerFieldSchema> fields) {
        if (original != null) DocxXml.open(original); // packaging check of the untouched upload (null: reused, checked when stored)
        var normalized = fieldRules.normalize(fields);
        var controls = inspector.inspect(compiled);
        List<String> issues = new ArrayList<>(inspector.problems(controls));
        Map<String, MarkerFieldSchema> byName = new LinkedHashMap<>();
        normalized.forEach(f -> byName.put(f.name(), f));
        Set<String> placed = new HashSet<>();

        for (var c : controls) {
            switch (c.kind()) {
                case SCALAR -> {
                    var f = byName.get(c.key());
                    if (f == null) issues.add("Biến trong văn bản chưa có cấu hình: " + c.key());
                    else if (f.type().equals("table")) issues.add("Biến bảng phải đặt ở dòng mẫu: " + c.key());
                    else if (f.type().equals("radio") || f.type().equals("checkbox") && f.options() != null)
                        issues.add("Biến lựa chọn cần một ô cho từng lựa chọn: " + c.key());
                    else placed.add(f.name());
                }
                case OPTION -> {
                    var f = byName.get(c.key());
                    if (f == null) issues.add("Lựa chọn không có cấu hình: " + c.tag());
                    else if (!CHOICE.contains(f.type()) || f.optionKeys() == null || !f.optionKeys().contains(c.option()))
                        issues.add("Lựa chọn không có trong schema: " + c.key() + ":" + c.option());
                    else placed.add(f.name());
                }
                case TABLE -> {
                    var f = byName.get(c.tableKey());
                    if (f == null || !f.type().equals("table")) issues.add("Bảng chưa có cấu hình: " + c.tableKey());
                    else placed.add(f.name());
                }
                case COLUMN -> {
                    var f = byName.get(c.tableKey());
                    if (f != null && f.type().equals("table") && f.columns().stream().noneMatch(col -> col.name().equals(c.column())))
                        issues.add("Cột không có trong schema: " + c.tableKey() + "." + c.column());
                }
            }
        }
        for (var f : normalized) {
            if (!placed.contains(f.name())) issues.add("Trường chưa được đặt vào văn bản: " + f.name());
            if (f.type().equals("table")) for (var col : f.columns())
                if (controls.stream().noneMatch(c -> c.kind() == Kind.COLUMN && c.tableKey().equals(f.name()) && c.column().equals(col.name())))
                    issues.add("Cột chưa có ô trong dòng mẫu: " + f.name() + "." + col.name());
            if ((f.type().equals("radio") || f.type().equals("checkbox") && f.options() != null) && f.optionKeys() != null)
                for (var key : f.optionKeys())
                    if (controls.stream().noneMatch(c -> c.kind() == Kind.OPTION && c.key().equals(f.name()) && key.equals(c.option())))
                        issues.add("Lựa chọn chưa có ô đánh dấu: " + f.name() + ":" + key);
        }
        if (!issues.isEmpty()) throw new MarkerTemplateValidationException(issues.stream().distinct().toList());
        return normalized;
    }
}
