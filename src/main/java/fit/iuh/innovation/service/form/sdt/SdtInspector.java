package fit.iuh.innovation.service.form.sdt;

import static fit.iuh.innovation.service.form.sdt.DocxXml.*;

import java.util.*;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Liệt kê các biến KLTN lưu dạng content control ({@code w:tag="kltn:..."}) trong thân văn bản,
 * header và footer.
 *
 * <p>Cú pháp tag:
 *
 * <pre>
 *   kltn:&lt;key&gt;                 biến đơn (văn bản, ngày, lựa chọn, chữ ký, ảnh…)
 *   kltn:&lt;key&gt;:&lt;option&gt;        một lựa chọn của nhóm checkbox / radio
 *   kltn:table:&lt;tableKey&gt;        dòng mẫu của bảng dữ liệu
 *   kltn:&lt;tableKey&gt;.&lt;column&gt;     biến ô trong dòng mẫu
 *   kltn:repeat:&lt;key&gt;           nhóm khối chứa chữ cố định và các control lồng bên trong
 * </pre>
 */
@Component
public class SdtInspector {

    /** Loại content control theo cú pháp tag (xem mô tả lớp). */
    public enum Kind {
        SCALAR,
        OPTION,
        TABLE,
        COLUMN,
        REPEAT
    }

    /** Một content control KLTN đã đọc: phần chứa, tag, loại và các thành phần của khóa. */
    public record SdtInfo(
            String part,
            String tag,
            Kind kind,
            String key,
            String option,
            String tableKey,
            String column,
            String alias,
            String controlType,
            String scope,
            Element element) {}

    /** Đọc các content control KLTN của file DOCX. */
    public List<SdtInfo> inspect(byte[] docx) {
        return inspect(DocxXml.open(docx));
    }

    /** Đọc các content control KLTN trong thân văn bản, header và footer của gói đã mở. */
    public List<SdtInfo> inspect(DocxXml pkg) {
        List<SdtInfo> out = new ArrayList<>();
        for (String part : pkg.storyParts()) {
            var nodes = pkg.doc(part).getElementsByTagNameNS(W, "sdt");
            for (int i = 0; i < nodes.getLength(); i++) {
                var sdt = (Element) nodes.item(i);
                var info = describe(part, sdt);
                if (info != null) out.add(info);
            }
        }
        return out;
    }

    /**
     * Lỗi cấu trúc: khóa sai dạng, control cột nằm ngoài dòng mẫu, một bảng có nhiều dòng mẫu. Một
     * biến đơn ĐƯỢC xuất hiện nhiều lần (vd. họ tên ở header và ở chỗ ký).
     */
    public List<String> problems(List<SdtInfo> controls) {
        List<String> issues = new ArrayList<>();
        Map<String, Integer> tables = new HashMap<>();
        for (var c : controls) {
            switch (c.kind()) {
                case REPEAT -> {
                    if (!"block".equals(c.scope()) || groupKey(c.element()) != null)
                        issues.add("Nhóm lặp lại phải là một khối văn bản độc lập: " + c.key());
                }
                case TABLE -> tables.merge(c.tableKey(), 1, Integer::sum);
                case COLUMN -> {
                    if (controls.stream()
                            .noneMatch(
                                    t ->
                                            t.kind() == Kind.TABLE
                                                    && t.tableKey().equals(c.tableKey())))
                        issues.add("Biến cột " + c.tag() + " nằm ngoài dòng mẫu của bảng.");
                }
                default -> {}
            }
            if (c.key() != null && !VariableKeys.isValidKey(c.key()))
                issues.add("Tên biến không hợp lệ: " + c.tag());
        }
        tables.forEach(
                (k, n) -> {
                    if (n > 1) issues.add("Bảng có nhiều dòng mẫu: " + k);
                });
        return issues;
    }

    public static SdtInfo describe(String part, Element sdt) {
        var pr = child(sdt, "sdtPr");
        String tag = val(child(pr, "tag"));
        if (tag == null || !tag.startsWith(VariableKeys.TAG_PREFIX)) return null;
        String alias = val(child(pr, "alias"));
        String body = tag.substring(VariableKeys.TAG_PREFIX.length());
        Kind kind;
        String key = null, option = null, tableKey = null, column = null;
        if (tag.startsWith("kltn:repeat:")) {
            kind = Kind.REPEAT;
            key = tag.substring("kltn:repeat:".length());
        } else if (tag.startsWith(VariableKeys.TABLE_TAG_PREFIX)) {
            kind = Kind.TABLE;
            tableKey = tag.substring(VariableKeys.TABLE_TAG_PREFIX.length());
        } else if (body.contains(".")) {
            kind = Kind.COLUMN;
            tableKey = body.substring(0, body.indexOf('.'));
            column = body.substring(body.indexOf('.') + 1);
            key = column;
        } else if (body.contains(":")) {
            kind = Kind.OPTION;
            key = body.substring(0, body.indexOf(':'));
            option = body.substring(body.indexOf(':') + 1);
        } else {
            kind = Kind.SCALAR;
            key = body;
        }
        return new SdtInfo(
                part,
                tag,
                kind,
                key,
                option,
                tableKey,
                column,
                alias,
                controlType(pr),
                scope(sdt),
                sdt);
    }

    /** Khóa nhóm lặp ({@code kltn:repeat:<key>}) gần nhất bao quanh phần tử; null nếu không có. */
    public static String groupKey(Element element) {
        for (Node node = element.getParentNode();
                node instanceof Element parent;
                node = parent.getParentNode()) {
            if (!is(parent, "sdt")) continue;
            String tag = val(child(child(parent, "sdtPr"), "tag"));
            if (tag != null && tag.startsWith("kltn:repeat:"))
                return tag.substring("kltn:repeat:".length());
        }
        return null;
    }

    static String controlType(Element pr) {
        if (pr == null) return "richText";
        for (var c : children(pr)) {
            String ns = c.getNamespaceURI(), local = c.getLocalName();
            if (W14.equals(ns) && "checkbox".equals(local)) return "checkbox";
            if (W15.equals(ns) && "repeatingSection".equals(local)) return "repeatingSection";
            if (W15.equals(ns) && "repeatingSectionItem".equals(local))
                return "repeatingSectionItem";
            if (W.equals(ns))
                switch (local) {
                    case "text":
                        return "text";
                    case "date":
                        return "date";
                    case "dropDownList":
                        return "dropDownList";
                    case "comboBox":
                        return "comboBox";
                    case "picture":
                        return "picture";
                    case "richText":
                        return "richText";
                    default:
                        break;
                }
        }
        return "richText";
    }

    static String scope(Element sdt) {
        Node parent = sdt.getParentNode();
        while (parent instanceof Element p
                && (is(p, "sdtContent") || is(p, "customXml") || is(p, "smartTag"))) {
            parent = p.getParentNode();
            if (parent instanceof Element ps && is(ps, "sdt")) parent = ps.getParentNode();
        }
        if (parent instanceof Element p) {
            if (is(p, "p") || is(p, "hyperlink") || is(p, "fldSimple")) return "inline";
            if (is(p, "tbl")) return "row";
            if (is(p, "tr")) return "cell";
        }
        return "block";
    }
}
