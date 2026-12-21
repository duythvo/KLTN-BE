package fit.iuh.innovation.service.form.sdt;

import static fit.iuh.innovation.service.form.sdt.DocxXml.*;

import java.util.Set;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * "Biến nổi": chuyển một biến văn bản inline thành hộp văn bản nổi DrawingML ({@code wp:anchor} +
 * {@code wps:txbx}) neo vào cùng đoạn văn, hoặc chuyển ngược lại thành inline. Trình soạn
 * (SuperDoc) hiển thị, sửa và kéo được các hộp văn bản này nhưng không có API để tạo, nên thay đổi
 * cấu trúc được làm ở đây.
 *
 * <pre>
 * &lt;w:r&gt;&lt;mc:AlternateContent&gt;&lt;mc:Choice Requires="wps"&gt;&lt;w:drawing&gt;&lt;wp:anchor …&gt;
 *   … &lt;wps:txbx&gt;&lt;w:txbxContent&gt;&lt;w:p&gt;&lt;w:sdt tag="kltn:key"&gt;[key]&lt;/w:sdt&gt;&lt;/w:p&gt;&lt;/w:txbxContent&gt; …
 * </pre>
 */
@Component
public class FloatingFieldTransformer {
    static final String WPS = "http://schemas.microsoft.com/office/word/2010/wordprocessingShape";
    static final String WP = SdtFillServiceImpl.WP;
    static final String A = SdtFillServiceImpl.A;
    private static final String XMLNS = "http://www.w3.org/2000/xmlns/";
    private static final Set<String> WRAPS =
            Set.of("Square", "Tight", "Through", "TopAndBottom", "None", "Behind");

    /**
     * @param mode {@code floating} (mặc định) hoặc {@code inline}
     * @param wrap Square | Tight | Through | TopAndBottom | None (trước chữ) | Behind (sau chữ)
     * @param offsetXPt khoảng cách ngang từ mép trái trang; {@code offsetYPt} tính từ đầu đoạn văn
     */
    public record FloatSpec(
            String key,
            String controlId,
            String mode,
            Double widthPt,
            Double heightPt,
            String wrap,
            Double offsetXPt,
            Double offsetYPt) {}

    /** Chuyển biến {@code spec.key()} sang nổi / inline theo {@code spec}; trả về DOCX mới. */
    public byte[] apply(byte[] docx, FloatSpec spec) {
        if (spec == null || !VariableKeys.isValidKey(spec.key()))
            throw fail("Tên biến không hợp lệ.");
        var pkg = DocxXml.open(docx);
        Document doc = pkg.doc(DOCUMENT);
        Element sdt = find(doc, spec.key(), spec.controlId());
        if (sdt == null) throw fail("Không tìm thấy biến [" + spec.key() + "] trong thân văn bản.");
        Element anchor = ancestor(sdt, WP, "anchor");
        boolean inline = "inline".equalsIgnoreCase(spec.mode());
        if (inline) {
            if (anchor == null) return docx;
            toInline(sdt);
        } else if (anchor == null) {
            if (!"inline".equals(SdtInspector.scope(sdt)))
                throw fail("Chỉ biến nằm trong dòng chữ mới chuyển thành ô nổi được.");
            float_(doc, sdt, spec);
        } else {
            update(anchor, spec);
        }
        pkg.markChanged(DOCUMENT);
        return pkg.write();
    }

    // ---------------------------------------------------------------- inline → floating

    private void float_(Document doc, Element sdt, FloatSpec spec) {
        declare(doc.getDocumentElement());
        var ids = new SdtFillServiceImpl.DrawingIds();
        ids.scan(doc);
        long cx = emu(clamp(spec.widthPt(), 120, 20, 560)),
                cy = emu(clamp(spec.heightPt(), 22, 10, 560));
        String xml =
                "<w:r xmlns:w=\""
                        + W
                        + "\" xmlns:mc=\""
                        + MC
                        + "\" xmlns:wp=\""
                        + WP
                        + "\" xmlns:a=\""
                        + A
                        + "\" xmlns:wps=\""
                        + WPS
                        + "\"><mc:AlternateContent><mc:Choice Requires=\"wps\"><w:drawing>"
                        + "<wp:anchor distT=\"0\" distB=\"0\" distL=\"114300\" distR=\"114300\" simplePos=\"0\" relativeHeight=\""
                        + (251659264 + ids.next())
                        + "\" behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\"><wp:simplePos x=\"0\" y=\"0\"/>"
                        + "<wp:positionH relativeFrom=\"page\"><wp:posOffset>"
                        + emu(clamp(spec.offsetXPt(), 72, 0, 600))
                        + "</wp:posOffset></wp:positionH>"
                        + "<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>"
                        + emu(clamp(spec.offsetYPt(), 0, -400, 800))
                        + "</wp:posOffset></wp:positionV>"
                        + "<wp:extent cx=\""
                        + cx
                        + "\" cy=\""
                        + cy
                        + "\"/><wp:effectExtent l=\"0\" t=\"0\" r=\"0\" b=\"0\"/><wp:wrapSquare wrapText=\"bothSides\"/>"
                        + "<wp:docPr id=\""
                        + ids.next()
                        + "\" name=\""
                        + TAG_PREFIX
                        + spec.key()
                        + "\"/><wp:cNvGraphicFramePr/>"
                        + "<a:graphic><a:graphicData uri=\""
                        + WPS
                        + "\"><wps:wsp><wps:cNvSpPr txBox=\"1\"/>"
                        + "<wps:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\""
                        + cx
                        + "\" cy=\""
                        + cy
                        + "\"/></a:xfrm>"
                        + "<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom><a:noFill/><a:ln><a:noFill/></a:ln></wps:spPr>"
                        + "<wps:txbx><w:txbxContent><w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"0\" w:line=\"240\" w:lineRule=\"auto\"/></w:pPr></w:p></w:txbxContent></wps:txbx>"
                        + "<wps:bodyPr rot=\"0\" vert=\"horz\" wrap=\"square\" lIns=\"0\" tIns=\"0\" rIns=\"0\" bIns=\"0\" anchor=\"t\" anchorCtr=\"0\"><a:spAutoFit/></wps:bodyPr>"
                        + "</wps:wsp></a:graphicData></a:graphic></wp:anchor></w:drawing></mc:Choice></mc:AlternateContent></w:r>";
        Element run = fragment(doc, xml);
        // SDT inline có thể nằm trực tiếp trong w:p hoặc trong hyperlink;
        // run neo thế vào đúng chỗ đó.
        sdt.getParentNode().insertBefore(run, sdt);
        Element boxParagraph =
                (Element) run.getElementsByTagNameNS(W, "txbxContent").item(0).getFirstChild();
        boxParagraph.appendChild(sdt);
        Element anchor = (Element) run.getElementsByTagNameNS(WP, "anchor").item(0);
        setWrap(anchor, spec.wrap() == null ? "Square" : spec.wrap());
    }

    // ---------------------------------------------------------------- nổi
    // → nổi (kích thước / kiểu bao chữ / vị trí)

    private void update(Element anchor, FloatSpec spec) {
        if (spec.widthPt() != null || spec.heightPt() != null) {
            Element extent = childNs(anchor, WP, "extent");
            long cx =
                    spec.widthPt() == null
                            ? Long.parseLong(extent.getAttribute("cx"))
                            : emu(clamp(spec.widthPt(), 120, 20, 560));
            long cy =
                    spec.heightPt() == null
                            ? Long.parseLong(extent.getAttribute("cy"))
                            : emu(clamp(spec.heightPt(), 22, 10, 560));
            extent.setAttribute("cx", Long.toString(cx));
            extent.setAttribute("cy", Long.toString(cy));
            var exts = anchor.getElementsByTagNameNS(A, "ext");
            for (int i = 0; i < exts.getLength(); i++) {
                var ext = (Element) exts.item(i);
                if (ext.hasAttribute("cx")) {
                    ext.setAttribute("cx", Long.toString(cx));
                    ext.setAttribute("cy", Long.toString(cy));
                }
            }
        }
        if (spec.offsetXPt() != null) offset(anchor, "positionH", spec.offsetXPt());
        if (spec.offsetYPt() != null) offset(anchor, "positionV", spec.offsetYPt());
        if (spec.wrap() != null) setWrap(anchor, spec.wrap());
    }

    private static void offset(Element anchor, String axis, double pt) {
        Element pos = childNs(anchor, WP, axis);
        if (pos == null) return;
        Element off = childNs(pos, WP, "posOffset");
        if (off == null) {
            // đang căn theo wp:align → chuyển sang khoảng cách cụ thể
            while (pos.getFirstChild() != null) pos.removeChild(pos.getFirstChild());
            off = anchor.getOwnerDocument().createElementNS(WP, "wp:posOffset");
            pos.appendChild(off);
        }
        off.setTextContent(Long.toString(emu(pt)));
    }

    /**
     * Hộp văn bản là hình chữ nhật: bao chữ Tight/Through xử lý như Square (nếu không Word cần đa
     * giác bao chữ).
     */
    static void setWrap(Element anchor, String wrap) {
        if (!WRAPS.contains(wrap)) throw fail("Kiểu bao quanh chữ không hợp lệ: " + wrap);
        Document d = anchor.getOwnerDocument();
        for (Element c : java.util.List.copyOf(childrenNs(anchor)))
            if (WP.equals(c.getNamespaceURI()) && c.getLocalName().startsWith("wrap"))
                anchor.removeChild(c);
        Element w =
                switch (wrap) {
                    case "TopAndBottom" -> d.createElementNS(WP, "wp:wrapTopAndBottom");
                    case "None", "Behind" -> d.createElementNS(WP, "wp:wrapNone");
                    default -> {
                        Element sq = d.createElementNS(WP, "wp:wrapSquare");
                        sq.setAttribute("wrapText", "bothSides");
                        yield sq;
                    }
                };
        anchor.setAttribute("behindDoc", "Behind".equals(wrap) ? "1" : "0");
        anchor.insertBefore(w, childNs(anchor, WP, "docPr"));
    }

    // ---------------------------------------------------------------- floating → inline

    private void toInline(Element sdt) {
        Element run = ancestor(sdt, W, "r");
        Element box = ancestor(sdt, W, "txbxContent");
        if (run == null || box == null) throw fail("Cấu trúc ô nổi không hợp lệ.");
        run.getParentNode().insertBefore(sdt, run);
        // Xóa hộp văn bản khi không còn gì khác trong đó (hộp được tạo cho riêng biến này).
        if (DocxXml.text(box).isBlank()) run.getParentNode().removeChild(run);
    }

    // ---------------------------------------------------------------- helpers

    /**
     * Content control của biến trong thân văn bản; bản sao dự phòng VML (do Word ghi) không bao giờ
     * là đích.
     */
    static Element find(Document doc, String key, String controlId) {
        var all = doc.getElementsByTagNameNS(W, "sdt");
        Element first = null;
        for (int i = 0; i < all.getLength(); i++) {
            var sdt = (Element) all.item(i);
            Element pr = child(sdt, "sdtPr");
            if (pr == null || !(TAG_PREFIX + key).equals(val(child(pr, "tag")))) continue;
            if (ancestor(sdt, MC, "Fallback") != null) continue;
            if (controlId != null && controlId.equals(val(child(pr, "id")))) return sdt;
            if (first == null) first = sdt;
        }
        return first;
    }

    static Element ancestor(Node n, String ns, String local) {
        for (Node p = n.getParentNode(); p != null; p = p.getParentNode())
            if (p instanceof Element e
                    && ns.equals(e.getNamespaceURI())
                    && local.equals(e.getLocalName())) return e;
        return null;
    }

    private static java.util.List<Element> childrenNs(Element e) {
        java.util.List<Element> out = new java.util.ArrayList<>();
        for (Node c = e.getFirstChild(); c != null; c = c.getNextSibling())
            if (c instanceof Element el) out.add(el);
        return out;
    }

    /** mc:Choice Requires="wps" phân giải prefix trong phạm vi, nên phải khai báo ở phần tử gốc. */
    private static void declare(Element root) {
        String[][] ns = {{"wps", WPS}, {"wp", WP}, {"a", A}, {"mc", MC}};
        for (String[] p : ns)
            if (!root.hasAttributeNS(XMLNS, p[0]))
                root.setAttributeNS(XMLNS, "xmlns:" + p[0], p[1]);
    }

    private static double clamp(Double v, double fallback, double min, double max) {
        double x = v == null || v.isNaN() ? fallback : v;
        return Math.max(min, Math.min(max, x));
    }

    static long emu(double pt) {
        return Math.round(pt * 12700);
    }

    static final String TAG_PREFIX = VariableKeys.TAG_PREFIX;
}
