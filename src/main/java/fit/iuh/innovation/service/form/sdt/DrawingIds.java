package fit.iuh.innovation.service.form.sdt;

import static fit.iuh.innovation.service.form.sdt.DocxXml.*;

import org.w3c.dom.Document;
import org.w3c.dom.Element;

/** Cấp id wp:docPr mới không trùng với id đã có trong văn bản. */
public final class DrawingIds {
    private int max = 1000;

    public void scan(Document doc) {
        var all = doc.getElementsByTagNameNS(WP, "docPr");
        for (int i = 0; i < all.getLength(); i++) {
            try {
                max = Math.max(max, Integer.parseInt(((Element) all.item(i)).getAttribute("id")));
            } catch (NumberFormatException ignored) {
            }
        }
    }

    public int next() {
        return ++max;
    }

    public void refresh(Element subtree) {
        var all = subtree.getElementsByTagNameNS(WP, "docPr");
        for (int i = 0; i < all.getLength(); i++)
            ((Element) all.item(i)).setAttribute("id", Integer.toString(next()));
    }
}
