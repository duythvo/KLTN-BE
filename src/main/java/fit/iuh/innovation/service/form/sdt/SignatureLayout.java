package fit.iuh.innovation.service.form.sdt;

import static fit.iuh.innovation.service.form.sdt.DocxXml.*;

import java.util.ArrayList;
import java.util.List;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Khối ký của văn bản hành chính: một bảng không viền, các cột rộng bằng nhau, mọi dòng của một
 * người ký căn giữa trên cùng một trục (ngày → chức danh → ghi chú → ô chữ ký → họ tên). Một người
 * ký: khối nằm ở nửa phải. Thay vùng [đoạn chứa {@code start} … đoạn chứa {@code end}] của thân văn
 * bản (đoạn văn hoặc bảng cũ dóng bằng tab).
 */
public final class SignatureLayout {
    private SignatureLayout() {}

    /**
     * Một người ký; chuỗi có thể chứa {tenBien} / {%anhChuKy} (được quét thành biến sau). null = ô
     * trống.
     */
    public record Signer(
            String date, List<String> titles, String note, String signature, String name) {}

    /** after: đoạn căn giữa đặt ngay dưới khối (vd "XÁC NHẬN CỦA CẤP TRÌNH KHEN THƯỞNG"). */
    public record Block(String start, String end, List<Signer> signers, String after) {}

    static final int TEXT_WIDTH =
            9360; // twips ≈ 16.5 cm (A4, lề 2 cm / 2.5 cm); cột chia đều theo % nên không phụ thuộc

    // lề

    /**
     * Thay từng vùng của {@code blocks} bằng khối ký dạng bảng; không có khối nào thì trả nguyên
     * file.
     */
    public static byte[] apply(byte[] docx, List<Block> blocks) {
        if (blocks == null || blocks.isEmpty()) return docx;
        var pkg = DocxXml.open(docx);
        Document doc = pkg.doc(DOCUMENT);
        Element body = child(doc.getDocumentElement(), "body");
        for (var block : blocks) {
            var nodes = children(body);
            int from = -1, to = -1;
            for (int i = 0; i < nodes.size() && from < 0; i++)
                if (text(nodes.get(i)).contains(block.start())) from = i;
            if (from < 0) throw fail("Không tìm thấy khối ký bắt đầu bằng: " + block.start());
            for (int i = from; i < nodes.size() && to < 0; i++)
                if (text(nodes.get(i)).contains(block.end())) to = i;
            if (to < 0) throw fail("Không tìm thấy cuối khối ký: " + block.end());
            Element rPr = baseRunProperties(nodes.get(from));
            var table = table(doc, block.signers(), rPr);
            body.insertBefore(table, nodes.get(from));
            if (block.after() != null)
                body.insertBefore(
                        spaced(paragraph(doc, block.after(), rPr, true, false)), nodes.get(from));
            for (int i = from; i <= to; i++) body.removeChild(nodes.get(i));
        }
        pkg.markChanged(DOCUMENT);
        return pkg.write();
    }

    private static Element table(Document d, List<Signer> signers, Element rPr) {
        // một người ký: thêm cột trống bên trái → khối nằm nửa phải trang
        List<Signer> cells = new ArrayList<>();
        if (signers.size() == 1) cells.add(null);
        cells.addAll(signers);
        var tbl = el(d, "tbl");
        var pr = el(d, "tblPr");
        var width = el(d, "tblW");
        width.setAttributeNS(W, "w:w", "5000");
        width.setAttributeNS(W, "w:type", "pct");
        pr.appendChild(width);
        pr.appendChild(el(d, "jc", "center"));
        var borders = el(d, "tblBorders");
        for (var side : List.of("top", "left", "bottom", "right", "insideH", "insideV"))
            borders.appendChild(el(d, side, "nil"));
        pr.appendChild(borders);
        var layout = el(d, "tblLayout");
        layout.setAttributeNS(W, "w:type", "fixed");
        pr.appendChild(layout);
        tbl.appendChild(pr);
        var grid = el(d, "tblGrid");
        // một người ký: cột trái 40 %, cột ký 60 %
        // (chức danh dài không xuống dòng); nhiều người ký: chia đều
        int[] pct = new int[cells.size()];
        for (int i = 0; i < pct.length; i++)
            pct[i] = signers.size() == 1 ? (i == 0 ? 2000 : 3000) : 5000 / cells.size();
        for (int share : pct) {
            var col = el(d, "gridCol");
            col.setAttributeNS(W, "w:w", String.valueOf(TEXT_WIDTH * share / 5000));
            grid.appendChild(col);
        }
        tbl.appendChild(grid);
        var tr = el(d, "tr");
        var trPr = el(d, "trPr");
        trPr.appendChild(el(d, "cantSplit")); // khối ký không bị ngắt sang trang sau giữa chừng
        tr.appendChild(trPr);
        for (int n = 0; n < cells.size(); n++) {
            var s = cells.get(n);
            var tc = el(d, "tc");
            var tcPr = el(d, "tcPr");
            var w = el(d, "tcW");
            w.setAttributeNS(W, "w:w", String.valueOf(pct[n]));
            w.setAttributeNS(W, "w:type", "pct");
            tcPr.appendChild(w);
            tc.appendChild(tcPr);
            if (s == null) tc.appendChild(el(d, "p"));
            else {
                if (s.date() != null) tc.appendChild(paragraph(d, s.date(), rPr, false, true));
                for (var title : s.titles()) tc.appendChild(paragraph(d, title, rPr, true, false));
                spaced(
                        (Element)
                                tc.getElementsByTagNameNS(W, "p")
                                        .item(0)); // cách đoạn văn phía trên
                if (s.note() != null) tc.appendChild(paragraph(d, s.note(), rPr, false, true));
                tc.appendChild(
                        paragraph(
                                d, s.signature() == null ? "" : s.signature(), rPr, false, false));
                tc.appendChild(paragraph(d, s.name() == null ? "" : s.name(), rPr, true, false));
            }
            tr.appendChild(tc);
        }
        tbl.appendChild(tr);
        return tbl;
    }

    /** Khoảng trống 12pt phía trên đoạn. */
    private static Element spaced(Element p) {
        var spacing = child(child(p, "pPr"), "spacing");
        if (spacing != null) spacing.setAttributeNS(W, "w:before", "240");
        return p;
    }

    private static Element paragraph(
            Document d, String text, Element base, boolean bold, boolean italic) {
        var p = el(d, "p");
        var pPr = el(d, "pPr");
        var spacing = el(d, "spacing");
        spacing.setAttributeNS(W, "w:before", "0");
        spacing.setAttributeNS(W, "w:after", "0");
        pPr.appendChild(spacing);
        var ind = el(d, "ind");
        ind.setAttributeNS(W, "w:left", "0");
        ind.setAttributeNS(W, "w:right", "0");
        ind.setAttributeNS(W, "w:firstLine", "0");
        pPr.appendChild(ind);
        pPr.appendChild(el(d, "jc", "center"));
        p.appendChild(pPr);
        if (!text.isEmpty()) {
            var rPr = base == null ? el(d, "rPr") : (Element) base.cloneNode(true);
            if (bold) rPr.appendChild(el(d, "b"));
            if (italic) rPr.appendChild(el(d, "i"));
            p.appendChild(SdtBuilder.run(d, text, rPr));
        }
        return p;
    }

    /** Phông / cỡ chữ của khối ký cũ (bỏ đậm, nghiêng, gạch chân, màu — khối mới tự đặt). */
    private static Element baseRunProperties(Element start) {
        var runs = start.getElementsByTagNameNS(W, "r");
        for (int i = 0; i < runs.getLength(); i++) {
            var rPr = child((Element) runs.item(i), "rPr");
            if (rPr == null) continue;
            var copy = (Element) rPr.cloneNode(true);
            for (var c : children(copy))
                if (is(c, "b")
                        || is(c, "bCs")
                        || is(c, "i")
                        || is(c, "iCs")
                        || is(c, "u")
                        || is(c, "color")
                        || is(c, "rStyle")
                        || is(c, "ins")
                        || is(c, "del")) copy.removeChild(c);
            return copy;
        }
        return null;
    }

    private static String text(Node n) {
        if (!(n instanceof Element e)) return "";
        var ts = e.getElementsByTagNameNS(W, "t");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < ts.getLength(); i++) sb.append(ts.item(i).getTextContent());
        return sb.toString();
    }
}
