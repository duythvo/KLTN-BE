package fit.iuh.innovation.service.form.sdt;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.*;
import java.util.List;
import java.util.regex.Pattern;

import static fit.iuh.innovation.service.form.sdt.DocxXml.*;

/**
 * "Nâng cấp lên v3": rewrites the explicit markers of an engine v2 template into the content controls of engine v3.
 * <pre>
 *   {{x}}                 → inline text/date control  kltn:x  showing [x]
 *   {{date:x:day|month|year}} → date control kltn:x with w:dateFormat dd / MM / yyyy
 *   {{check:x}}           → checkbox control kltn:x (single yes/no box)
 *   {{check:x:opt}}       → checkbox control kltn:x:opt (one box of a choice group)
 *   {{sig:x}}             → picture frame control kltn:x (inline placeholder image named x)
 *   {{#table:t}} … {{t.col}} … {{/table:t}} in one row → row control kltn:table:t, cells kltn:t.col
 * </pre>
 * Only the marker text is replaced: run formatting (font, size, bold) is carried into the new control, every other
 * part of the document is left byte-for-byte as it was. The field schema is carried over unchanged.
 */
@Component
public class MarkerToSdtMigrator {
    private static final Pattern TOKEN = Pattern.compile("\\{\\{([^{}]+)}}");
    private static final Map<String, String> DATE_PARTS = Map.of("day", "dd", "month", "MM", "year", "yyyy");

    public record Result(byte[] docx, List<MarkerFieldSchema> fields, int converted, List<String> warnings) {}

    public Result migrate(byte[] compiledV2, List<MarkerFieldSchema> fields) {
        var pkg = DocxXml.open(compiledV2);
        Map<String, MarkerFieldSchema> byName = new LinkedHashMap<>();
        for (var f : fields) byName.put(f.name(), f);
        List<String> warnings = new ArrayList<>();
        int converted = 0;
        Set<Element> wrappedRows = Collections.newSetFromMap(new IdentityHashMap<>());
        var ids = new SdtFillService.DrawingIds();
        for (String part : pkg.storyParts()) ids.scan(pkg.doc(part));

        for (String part : pkg.storyParts()) {
            Document doc = pkg.doc(part);
            boolean changed = false;
            for (Element p : paragraphs(doc)) {
                // last marker first, so earlier offsets stay valid
                List<int[]> spans = new ArrayList<>();
                List<String> bodies = new ArrayList<>();
                var m = TOKEN.matcher(paragraphText(p));
                while (m.find()) { spans.add(new int[]{m.start(), m.end()}); bodies.add(m.group(1)); }
                for (int i = spans.size() - 1; i >= 0; i--) {
                    var run = isolate(p, spans.get(i)[0], spans.get(i)[1]);
                    if (run == null) { warnings.add("Không tách được marker {{" + bodies.get(i) + "}} (nằm vắt qua nhiều đoạn định dạng lồng nhau)."); continue; }
                    Element rPr = child(run, "rPr");
                    Element replacement = convert(pkg, part, doc, bodies.get(i), rPr == null ? null : (Element) rPr.cloneNode(true), byName, p, wrappedRows, ids, warnings);
                    if (replacement != null) run.getParentNode().insertBefore(replacement, run);
                    run.getParentNode().removeChild(run);
                    converted++;
                    changed = true;
                }
            }
            if (changed) pkg.markChanged(part);
        }
        return new Result(pkg.write(), fields, converted, warnings);
    }

    // ------------------------------------------------------------------ marker → control

    private Element convert(DocxXml pkg, String part, Document d, String body, Element rPr, Map<String, MarkerFieldSchema> byName,
                            Element paragraph, Set<Element> wrappedRows, SdtFillService.DrawingIds ids, List<String> warnings) {
        String[] pieces = body.split(":", -1);
        if (pieces.length == 2 && (pieces[0].equals("#table") || pieces[0].equals("/table"))) {
            if (pieces[0].equals("#table")) wrapRow(d, paragraph, pieces[1], byName.get(pieces[1]), wrappedRows, warnings);
            return null;
        }
        if (pieces.length == 2 && pieces[0].equals("sig")) return picture(pkg, part, d, byName.get(pieces[1]), pieces[1], rPr, ids);
        if (pieces[0].equals("check") && (pieces.length == 2 || pieces.length == 3)) {
            var f = byName.get(pieces[1]);
            String option = pieces.length == 3 ? pieces[2] : null;
            String alias = label(f, pieces[1]) + (option == null ? "" : ": " + optionLabel(f, option));
            return checkbox(d, VariableKeys.TAG_PREFIX + pieces[1] + (option == null ? "" : ":" + option), alias, rPr);
        }
        if (pieces.length == 3 && pieces[0].equals("date") && DATE_PARTS.containsKey(pieces[2])) {
            return date(d, VariableKeys.TAG_PREFIX + pieces[1], label(byName.get(pieces[1]), pieces[1]), "[" + pieces[1] + "]", DATE_PARTS.get(pieces[2]), rPr);
        }
        if (body.contains(".")) { // table cell
            String table = body.substring(0, body.indexOf('.')), column = body.substring(body.indexOf('.') + 1);
            var f = byName.get(table);
            String alias = f == null || f.columns() == null ? column
                    : f.columns().stream().filter(c -> c.name().equals(column)).map(MarkerFieldSchema::label).findFirst().orElse(column);
            return SdtBuilder.inlineText(d, VariableKeys.TAG_PREFIX + body, alias, "[" + column + "]", rPr);
        }
        var f = byName.get(body);
        if (f != null && f.type().equals("date"))
            return date(d, VariableKeys.TAG_PREFIX + body, label(f, body), "[" + body + "]", "dd/MM/yyyy", rPr);
        if (f != null && Set.of("signature", "image").contains(f.type())) return picture(pkg, part, d, f, body, rPr, ids);
        return SdtBuilder.inlineText(d, VariableKeys.TAG_PREFIX + body, label(f, body), "[" + body + "]", rPr);
    }

    private static String label(MarkerFieldSchema f, String fallback) { return f == null || f.label() == null ? fallback : f.label(); }

    private static String optionLabel(MarkerFieldSchema f, String key) {
        if (f == null || f.optionKeys() == null || f.options() == null) return key;
        int i = f.optionKeys().indexOf(key);
        return i >= 0 && i < f.options().size() ? f.options().get(i) : key;
    }

    private static Element date(Document d, String tag, String alias, String placeholder, String format, Element rPr) {
        var sdt = SdtBuilder.inlineText(d, tag, alias, placeholder, rPr);
        var pr = child(sdt, "sdtPr");
        pr.removeChild(child(pr, "text"));
        var date = el(d, "date");
        date.appendChild(el(d, "dateFormat", format));
        date.appendChild(el(d, "lid", "vi-VN"));
        date.appendChild(el(d, "storeMappedDataAs", "dateTime"));
        date.appendChild(el(d, "calendar", "gregorian"));
        pr.appendChild(date);
        return sdt;
    }

    private static Element checkbox(Document d, String tag, String alias, Element rPr) {
        var sdt = SdtBuilder.inlineText(d, tag, alias, "☐", rPr);
        var pr = child(sdt, "sdtPr");
        pr.removeChild(child(pr, "text"));
        var box = d.createElementNS(W14, "w14:checkbox");
        var checked = d.createElementNS(W14, "w14:checked");
        checked.setAttributeNS(W14, "w14:val", "0");
        box.appendChild(checked);
        var on = d.createElementNS(W14, "w14:checkedState");
        on.setAttributeNS(W14, "w14:val", "2612");
        on.setAttributeNS(W14, "w14:font", "MS Gothic");
        var off = d.createElementNS(W14, "w14:uncheckedState");
        off.setAttributeNS(W14, "w14:val", "2610");
        off.setAttributeNS(W14, "w14:font", "MS Gothic");
        box.appendChild(on);
        box.appendChild(off);
        pr.appendChild(box);
        return sdt;
    }

    /** Picture frame like the editor's "Ô chữ ký": a rich-text control holding an inline placeholder image named after the key. */
    private static Element picture(DocxXml pkg, String part, Document d, MarkerFieldSchema f, String key, Element rPr, SdtFillService.DrawingIds ids) {
        double widthPt = f != null && f.signature() != null && f.signature().widthPt() != null ? f.signature().widthPt() : 150;
        double heightPt = Math.round(widthPt * 0.4);
        boolean signature = f == null || !"image".equals(f.type());
        String text = (signature ? "Chữ ký" : "Hình ảnh") + " [" + key + "]";
        String media = "media/kltn_frame_" + key + "_" + UUID.randomUUID().toString().substring(0, 8) + ".png";
        pkg.put("word/" + media, placeholderPng(text, (int) Math.round(widthPt * 2), (int) Math.round(heightPt * 2)));
        SdtFillService.ensureContentType(pkg, "png", "image/png");
        String relId = SdtFillService.addRelationship(pkg, part, media);
        long cx = Math.round(widthPt * SdtFillService.EMU_PER_PT), cy = Math.round(heightPt * SdtFillService.EMU_PER_PT);
        int id = ids.next();
        String name = escape(key);
        String xml = "<w:r xmlns:w=\"" + W + "\"><w:drawing><wp:inline xmlns:wp=\"" + SdtFillService.WP + "\" distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\">"
                + "<wp:extent cx=\"" + cx + "\" cy=\"" + cy + "\"/><wp:docPr id=\"" + id + "\" name=\"" + name + "\" descr=\"" + escape(text) + "\"/>"
                + "<a:graphic xmlns:a=\"" + SdtFillService.A + "\"><a:graphicData uri=\"" + SdtFillService.PIC + "\"><pic:pic xmlns:pic=\"" + SdtFillService.PIC + "\">"
                + "<pic:nvPicPr><pic:cNvPr id=\"0\" name=\"" + name + "\"/><pic:cNvPicPr/></pic:nvPicPr>"
                + "<pic:blipFill><a:blip xmlns:r=\"" + SdtFillService.R + "\" r:embed=\"" + relId + "\"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>"
                + "<pic:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"" + cx + "\" cy=\"" + cy + "\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></pic:spPr>"
                + "</pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r>";
        var sdt = el(d, "sdt");
        var pr = el(d, "sdtPr");
        pr.appendChild(el(d, "alias", text));
        pr.appendChild(el(d, "tag", VariableKeys.TAG_PREFIX + key));
        pr.appendChild(el(d, "id", SdtBuilder.newId()));
        pr.appendChild(el(d, "richText"));
        sdt.appendChild(pr);
        var content = el(d, "sdtContent");
        content.appendChild(DocxXml.fragment(d, xml));
        sdt.appendChild(content);
        return sdt;
    }

    static byte[] placeholderPng(String text, int w, int h) {
        var img = new BufferedImage(Math.max(w, 40), Math.max(h, 20), BufferedImage.TYPE_INT_RGB);
        var g = img.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(new Color(0xECFDF5));
            g.fillRect(0, 0, img.getWidth(), img.getHeight());
            g.setColor(new Color(0x059669));
            g.setStroke(new BasicStroke(3, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 1, new float[]{10, 6}, 0));
            g.drawRect(2, 2, img.getWidth() - 5, img.getHeight() - 5);
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.max(12, img.getHeight() / 6)));
            var fm = g.getFontMetrics();
            g.drawString(text, Math.max(6, (img.getWidth() - fm.stringWidth(text)) / 2), (img.getHeight() + fm.getAscent()) / 2 - 2);
        } finally {
            g.dispose();
        }
        try (var out = new ByteArrayOutputStream()) {
            ImageIO.write(img, "png", out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String escape(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static void wrapRow(Document d, Element paragraph, String tableKey, MarkerFieldSchema f, Set<Element> wrapped, List<String> warnings) {
        Element tr = null;
        for (Node n = paragraph.getParentNode(); n instanceof Element e; n = n.getParentNode()) if (is(e, "tr")) { tr = e; break; }
        if (tr == null) { warnings.add("Marker bảng " + tableKey + " không nằm trong hàng của bảng."); return; }
        if (!wrapped.add(tr)) return;
        var wrapper = SdtBuilder.rowWrapper(d, VariableKeys.TABLE_TAG_PREFIX + tableKey, label(f, tableKey));
        tr.getParentNode().insertBefore(wrapper, tr);
        child(wrapper, "sdtContent").appendChild(tr);
    }

    // ------------------------------------------------------------------ text surgery

    /** Paragraphs of the part, skipping the VML fallback copy of text boxes (the DrawingML branch is migrated). */
    private static List<Element> paragraphs(Document doc) {
        List<Element> out = new ArrayList<>();
        var all = doc.getElementsByTagNameNS(W, "p");
        outer:
        for (int i = 0; i < all.getLength(); i++) {
            var p = (Element) all.item(i);
            for (Node n = p.getParentNode(); n instanceof Element e; n = n.getParentNode())
                if (MC.equals(e.getNamespaceURI()) && "Fallback".equals(e.getLocalName())) continue outer;
            out.add(p);
        }
        return out;
    }

    /** w:t of this paragraph only (not of text boxes anchored in it), in document order. */
    private static List<Element> texts(Element p) {
        List<Element> out = new ArrayList<>();
        var all = p.getElementsByTagNameNS(W, "t");
        for (int i = 0; i < all.getLength(); i++) {
            var t = (Element) all.item(i);
            if (owner(t) == p && !insideDeletion(t, p)) out.add(t);
        }
        return out;
    }

    private static Element owner(Element t) {
        for (Node n = t.getParentNode(); n instanceof Element e; n = n.getParentNode()) if (is(e, "p")) return e;
        return null;
    }

    private static boolean insideDeletion(Element t, Element p) {
        for (Node n = t.getParentNode(); n != null && n != p; n = n.getParentNode()) {
            if (is(n, "del") || is(n, "moveFrom")) return true;
            // v2 reads the supported mc:Choice branch only; the fallback copy stays untouched
            if (MC.equals(n.getNamespaceURI()) && "Fallback".equals(n.getLocalName())) return true;
        }
        return false;
    }

    private static String paragraphText(Element p) {
        var sb = new StringBuilder();
        for (var t : texts(p)) sb.append(t.getTextContent());
        return sb.toString();
    }

    /**
     * Gathers the characters [start, end) of the paragraph text into one run of their own and returns it.
     * The marker text is moved into the w:t where it starts; the remainder of that w:t goes into a new run after it.
     */
    private static Element isolate(Element p, int start, int end) {
        var ts = texts(p);
        int pos = 0;
        Element first = null;
        int firstOffset = 0;
        StringBuilder marker = new StringBuilder();
        for (var t : ts) {
            String s = t.getTextContent();
            int a = pos, b = pos + s.length();
            pos = b;
            if (b <= start || a >= end) continue;
            int from = Math.max(start, a) - a, to = Math.min(end, b) - a;
            if (first == null) {
                first = t;
                firstOffset = from;
                marker.append(s, from, to);
                // keep before + marker in t for now; the tail after the marker (if any) is re-added below
                t.setTextContent(s.substring(0, from) + s.substring(from, to) + s.substring(to));
                if (to < s.length()) { // marker ends inside the same w:t
                    return split(first, firstOffset, firstOffset + marker.length());
                }
            } else {
                marker.append(s, from, to);
                t.setTextContent(s.substring(to));
                first.setTextContent(first.getTextContent() + s.substring(from, to));
                if (to < s.length() || b >= end) break;
            }
        }
        if (first == null) return null;
        return split(first, firstOffset, firstOffset + marker.length());
    }

    /** Splits the run holding {@code t} so that t's characters [from, to) form a run of their own; returns that run. */
    private static Element split(Element t, int from, int to) {
        var run = (Element) t.getParentNode();
        if (!is(run, "r")) return null;
        String s = t.getTextContent();
        Document d = run.getOwnerDocument();
        var rPr = child(run, "rPr");
        var parent = run.getParentNode();

        Element before = null;
        if (from > 0) {
            before = (Element) run.cloneNode(false);
            if (rPr != null) before.appendChild(rPr.cloneNode(true));
            for (Node n = run.getFirstChild(); n != null && n != t; ) {
                Node next = n.getNextSibling();
                if (n != rPr) before.appendChild(n);
                n = next;
            }
            before.appendChild(textNode(d, s.substring(0, from)));
        } else {
            for (Node n = run.getFirstChild(); n != null && n != t; ) { // children before t stay in front of the marker
                Node next = n.getNextSibling();
                if (n != rPr) {
                    if (before == null) { before = (Element) run.cloneNode(false); if (rPr != null) before.appendChild(rPr.cloneNode(true)); }
                    before.appendChild(n);
                }
                n = next;
            }
        }
        Element after = null;
        if (to < s.length() || t.getNextSibling() != null) {
            after = (Element) run.cloneNode(false);
            if (rPr != null) after.appendChild(rPr.cloneNode(true));
            if (to < s.length()) after.appendChild(textNode(d, s.substring(to)));
            for (Node n = t.getNextSibling(); n != null; ) { Node next = n.getNextSibling(); after.appendChild(n); n = next; }
        }
        t.setTextContent(s.substring(from, to));
        t.setAttributeNS("http://www.w3.org/XML/1998/namespace", "xml:space", "preserve");
        if (before != null) parent.insertBefore(before, run);
        if (after != null) parent.insertBefore(after, run.getNextSibling());
        return run;
    }

    private static Element textNode(Document d, String s) {
        var t = el(d, "t");
        t.setAttributeNS("http://www.w3.org/XML/1998/namespace", "xml:space", "preserve");
        t.setTextContent(s);
        return t;
    }
}
