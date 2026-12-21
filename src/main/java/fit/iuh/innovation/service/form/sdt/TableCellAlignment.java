package fit.iuh.innovation.service.form.sdt;

import static fit.iuh.innovation.service.form.sdt.DocxXml.W;

import org.w3c.dom.Element;

/**
 * Ô nội dung của bảng mặc định căn trái (dòng tiêu đề giữ nguyên): đoạn trong ô đang căn đều hai
 * bên ({@code both} / {@code distribute}) chuyển sang căn trái. Cột hẹp căn đều làm khoảng cách
 * giữa các chữ (Word) hoặc giữa các ký tự (PDF) giãn rất rộng. Ô căn giữa / phải giữ nguyên.
 */
public final class TableCellAlignment {
    private static final java.util.Set<String> JUSTIFIED =
            java.util.Set.of(
                    "both",
                    "distribute",
                    "lowKashida",
                    "mediumKashida",
                    "highKashida",
                    "thaiDistribute");

    private TableCellAlignment() {}

    /**
     * @return true nếu có đoạn được đổi
     */
    public static boolean apply(DocxXml pkg) {
        boolean any = false;
        for (String part : pkg.storyParts()) {
            boolean changed = false;
            var tables = pkg.doc(part).getElementsByTagNameNS(W, "tbl");
            for (int t = 0; t < tables.getLength(); t++) {
                var rows = DocxXml.children((Element) tables.item(t), "tr");
                for (int r = headerRows(rows);
                        r < rows.size();
                        r++) // dòng tiêu đề giữ nguyên định dạng
                for (Element cell : DocxXml.children(rows.get(r), "tc")) changed |= leftAlign(cell);
            }
            if (changed) {
                pkg.markChanged(part);
                any = true;
            }
        }
        return any;
    }

    /**
     * Dòng tiêu đề: các dòng đầu được đánh dấu "lặp lại làm dòng tiêu đề" (w:tblHeader), không có
     * thì là dòng đầu tiên.
     */
    static int headerRows(java.util.List<Element> rows) {
        int marked = 0;
        for (Element row : rows) {
            Element trPr = DocxXml.child(row, "trPr");
            if (trPr != null && DocxXml.child(trPr, "tblHeader") != null) marked++;
            else break;
        }
        return marked > 0 ? marked : Math.min(1, rows.size());
    }

    private static boolean leftAlign(Element cell) {
        boolean changed = false;
        var jcs = cell.getElementsByTagNameNS(W, "jc");
        for (int j = 0; j < jcs.getLength(); j++) {
            Element jc = (Element) jcs.item(j);
            if (!"pPr".equals(jc.getParentNode().getLocalName()))
                continue; // w:jc của bảng (tblPr) không đụng
            if (JUSTIFIED.contains(jc.getAttributeNS(W, "val"))) {
                jc.setAttributeNS(W, "w:val", "left");
                changed = true;
            }
        }
        return changed;
    }
}
