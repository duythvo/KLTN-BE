package fit.iuh.innovation.service.form.sdt;

import static fit.iuh.innovation.service.form.sdt.DocxXml.*;

import java.security.SecureRandom;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/** Tạo content control (w:sdt) tương thích Word. */
final class SdtBuilder {
    private static final SecureRandom RANDOM = new SecureRandom();

    private SdtBuilder() {}

    static String newId() {
        return Integer.toString(1 + RANDOM.nextInt(Integer.MAX_VALUE - 1));
    }

    /**
     * Content control văn bản thuần inline: {@code <w:sdt>…<w:r><w:t>[key]</w:t></w:r></w:sdt>}.
     */
    static Element inlineText(
            Document d, String tag, String alias, String placeholder, Element runProperties) {
        var sdt = el(d, "sdt");
        var pr = el(d, "sdtPr");
        if (runProperties != null) pr.appendChild(runProperties.cloneNode(true));
        if (alias != null && !alias.isBlank()) pr.appendChild(el(d, "alias", alias));
        pr.appendChild(el(d, "tag", tag));
        pr.appendChild(el(d, "id", newId()));
        pr.appendChild(el(d, "text"));
        sdt.appendChild(pr);
        var content = el(d, "sdtContent");
        content.appendChild(run(d, placeholder, runProperties));
        sdt.appendChild(content);
        return sdt;
    }

    /** Content control cấp dòng bọc một dòng bảng; đánh dấu dòng mẫu được lặp của bảng dữ liệu. */
    static Element rowWrapper(Document d, String tag, String alias) {
        var sdt = el(d, "sdt");
        var pr = el(d, "sdtPr");
        if (alias != null && !alias.isBlank()) pr.appendChild(el(d, "alias", alias));
        pr.appendChild(el(d, "tag", tag));
        pr.appendChild(el(d, "id", newId()));
        sdt.appendChild(pr);
        sdt.appendChild(el(d, "sdtContent"));
        return sdt;
    }

    static Element run(Document d, String text, Element runProperties) {
        var r = el(d, "r");
        if (runProperties != null) r.appendChild(runProperties.cloneNode(true));
        var t = el(d, "t");
        t.setAttributeNS("http://www.w3.org/XML/1998/namespace", "xml:space", "preserve");
        t.setTextContent(text);
        r.appendChild(t);
        return r;
    }
}
