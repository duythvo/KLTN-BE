package fit.iuh.innovation.service.form.sdt;

import static fit.iuh.innovation.service.form.sdt.DocxXml.*;

import java.util.ArrayList;
import java.util.List;
import org.w3c.dom.Element;

/**
 * Repairs OOXML that renders in the web editor but that Microsoft Word refuses to open ("Word
 * experienced an error trying to open the file").
 *
 * <p>Known case: a floating picture whose {@code wp:positionH}/{@code wp:positionV} holds both
 * {@code wp:align} and {@code wp:posOffset}. The schema allows exactly one of them. Older v3
 * templates got both from the editor (picture frames converted to floating), so the repair runs on
 * save, on generation and on download of stored templates. The offset is kept: it is what the
 * author placed (alignment was always "left" with offset 0 in those files).
 */
public final class OoxmlRepair {
    static final String WP =
            "http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing";

    private OoxmlRepair() {}

    /** Returns the repaired package, or the very same array when nothing had to change. */
    public static byte[] repair(byte[] docx) {
        var pkg = DocxXml.open(docx);
        return repair(pkg) ? pkg.write() : docx;
    }

    /** Repairs in place; true when a part changed (the caller writes the package). */
    public static boolean repair(DocxXml pkg) {
        boolean any = false;
        for (String part : pkg.storyParts()) {
            var doc = pkg.doc(part);
            boolean changed = false;
            for (String axis : List.of("positionH", "positionV")) {
                var nodes = doc.getElementsByTagNameNS(WP, axis);
                List<Element> positions = new ArrayList<>();
                for (int i = 0; i < nodes.getLength(); i++) positions.add((Element) nodes.item(i));
                for (var position : positions) {
                    Element align = childNs(position, WP, "align"),
                            offset = childNs(position, WP, "posOffset");
                    if (align != null && offset != null) {
                        position.removeChild(align);
                        changed = true;
                    }
                }
            }
            if (changed) {
                pkg.markChanged(part);
                any = true;
            }
        }
        return any;
    }
}
