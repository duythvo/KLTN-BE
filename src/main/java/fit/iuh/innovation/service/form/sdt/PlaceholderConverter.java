package fit.iuh.innovation.service.form.sdt;

import static fit.iuh.innovation.service.form.sdt.DocxXml.*;

import java.util.*;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Turns a Word file written with "{tenBien}" placeholders into a v3 template — the same steps a
 * person does in the editor: drop guidance lines, "Quét bảng" the table rows marked
 * {#list}…{/list}, wrap paragraphs between {#list} and {/list} in a repeat group, and sweep every
 * {key} / {%key} into a content control (the run's formatting is kept). Inline sections {#x}…{/x}
 * inside a repeated paragraph: markers dropped; a section without any variable (fixed text that
 * only showed for a flag, e.g. ", đồng tác giả") is dropped.
 */
public final class PlaceholderConverter {
    private PlaceholderConverter() {}

    /**
     * PARAGRAPH: drop paragraphs starting with the text · TO_END: drop from that paragraph to the
     * end · INLINE: drop the text.
     */
    public enum RemovalKind {
        PARAGRAPH,
        TO_END,
        INLINE
    }

    public record Removal(RemovalKind kind, String text) {}

    /** A table (rows repeated) or repeat group (paragraphs repeated) and its child variables. */
    public record Loop(String name, boolean table, List<String> columns) {}

    /** scalars: top-level variables → true for a picture ({%key}). */
    public record Result(byte[] docx, LinkedHashMap<String, Boolean> scalars, List<Loop> loops) {}

    static final Pattern TOKEN = Pattern.compile("\\{([%#/]?)([A-Za-z_][A-Za-z0-9_]*)}");

    public static Result convert(
            byte[] source, List<Removal> removals, Function<String, String> labelOf) {
        return convert(
                source, removals, labelOf, path -> path.substring(path.lastIndexOf('.') + 1));
    }

    /**
     * nameOf: variable name in Word for a placeholder ("fullName" → "ho_ten"; a column "list.col").
     * The result keeps the placeholder keys; the content controls carry the names.
     */
    public static Result convert(
            byte[] source,
            List<Removal> removals,
            Function<String, String> labelOf,
            Function<String, String> nameOf) {
        byte[] docx = removeGuidance(source, removals);
        List<Loop> loops = new ArrayList<>();
        docx = tableLoops(docx, loops, labelOf, nameOf);
        var pkg = DocxXml.open(docx);
        Document doc = pkg.doc(DOCUMENT);
        repeatGroups(doc, loops, labelOf, nameOf);
        var scalars = sweep(doc, loops, labelOf, nameOf);
        pkg.markChanged(DOCUMENT);
        return new Result(pkg.write(), scalars, loops);
    }

    // ---------------------------------------------------------------- guidance

    static byte[] removeGuidance(byte[] source, List<Removal> removals) {
        if (removals == null || removals.isEmpty()) return source;
        var pkg = DocxXml.open(source);
        Document doc = pkg.doc(DOCUMENT);
        Element body = child(doc.getDocumentElement(), "body");
        for (var r : removals) {
            switch (r.kind()) {
                case PARAGRAPH -> {
                    for (var p : paragraphs(doc))
                        if (text(p).trim().startsWith(r.text())) p.getParentNode().removeChild(p);
                }
                case TO_END -> {
                    Element from =
                            children(body).stream()
                                    .filter(e -> is(e, "p") && text(e).trim().startsWith(r.text()))
                                    .findFirst()
                                    .orElse(null);
                    if (from == null) break;
                    for (Node n = from, next; n != null; n = next) {
                        next = n.getNextSibling();
                        if (!(n instanceof Element e && is(e, "sectPr"))) body.removeChild(n);
                    }
                }
                case INLINE -> {
                    var ts = doc.getElementsByTagNameNS(W, "t");
                    for (int i = 0; i < ts.getLength(); i++) {
                        var t = ts.item(i);
                        if (t.getTextContent().contains(r.text()))
                            t.setTextContent(
                                    t.getTextContent()
                                            .replace(r.text(), "")
                                            .replaceAll(" {2,}", " "));
                    }
                }
            }
        }
        pkg.markChanged(DOCUMENT);
        return pkg.write();
    }

    // ---------------------------------------------------------------- tables:
    // {#list}…{/list} in one row

    static byte[] tableLoops(
            byte[] docx,
            List<Loop> loops,
            Function<String, String> labelOf,
            Function<String, String> nameOf) {
        var transformer = new TableFieldTransformer(new TableClassifier());
        for (int guard = 0; guard < 50; guard++) {
            var pkg = DocxXml.open(docx);
            Document doc = pkg.doc(DOCUMENT);
            var tables = TableClassifier.bodyTables(doc);
            boolean found = false;
            for (int ti = 0; ti < tables.size() && !found; ti++) {
                var rows = TableClassifier.rows(tables.get(ti));
                for (int ri = 0; ri < rows.size() && !found; ri++) {
                    var row = rows.get(ri);
                    if (row.tableTag() != null) continue;
                    Matcher open =
                            Pattern.compile("\\{#([A-Za-z_][A-Za-z0-9_]*)}")
                                    .matcher(text(row.tr()));
                    if (!open.find()) continue;
                    String name = open.group(1);
                    List<TableFieldTransformer.ColumnSpec> specs = new ArrayList<>();
                    List<String> keys = new ArrayList<>();
                    for (var cell : row.cells()) {
                        if (cell.vContinue()) continue;
                        Matcher m = TOKEN.matcher(text(cell.tc()));
                        while (m.find())
                            if (m.group(1).isEmpty()) {
                                specs.add(
                                        new TableFieldTransformer.ColumnSpec(
                                                cell.gridStart(),
                                                nameOf.apply(name + "." + m.group(2)),
                                                labelOf.apply(name + "." + m.group(2))));
                                keys.add(m.group(2));
                                break; // one variable per cell
                            }
                    }
                    if (specs.isEmpty()) continue;
                    docx = transformer.apply(docx, ti, nameOf.apply(name), specs, 1, ri).docx();
                    loops.add(new Loop(name, true, keys));
                    found = true;
                }
            }
            if (!found) return docx;
        }
        throw fail("Quá nhiều bảng lặp trong mẫu.");
    }

    // ---------------------------------------------------------------- paragraphs:
    // {#list} … {/list}

    static void repeatGroups(
            Document doc,
            List<Loop> loops,
            Function<String, String> labelOf,
            Function<String, String> nameOf) {
        Element body = child(doc.getDocumentElement(), "body");
        for (int guard = 0; guard < 50; guard++) {
            var blocks = children(body);
            int start = -1;
            String name = null;
            for (int i = 0; i < blocks.size() && start < 0; i++) {
                Matcher m =
                        Pattern.compile("^\\{#([A-Za-z_][A-Za-z0-9_]*)}$")
                                .matcher(text(blocks.get(i)).trim());
                if (is(blocks.get(i), "p") && m.find()) {
                    start = i;
                    name = m.group(1);
                }
            }
            if (start < 0) return;
            int end = -1;
            for (int i = start + 1; i < blocks.size() && end < 0; i++)
                if (text(blocks.get(i)).trim().equals("{/" + name + "}")) end = i;
            if (end < 0) throw fail("Thiếu {/" + name + "} của nhóm lặp.");
            var sdt = el(doc, "sdt");
            var pr = el(doc, "sdtPr");
            pr.appendChild(el(doc, "alias", labelOf.apply(name)));
            pr.appendChild(el(doc, "tag", "kltn:repeat:" + nameOf.apply(name)));
            pr.appendChild(el(doc, "id", SdtBuilder.newId()));
            sdt.appendChild(pr);
            var content = el(doc, "sdtContent");
            sdt.appendChild(content);
            body.insertBefore(sdt, blocks.get(start));
            Set<String> columns = new LinkedHashSet<>();
            for (int i = start + 1; i < end; i++) {
                var block = blocks.get(i);
                for (var t : textNodes(block)) t.setTextContent(dropSections(t.getTextContent()));
                Matcher m = TOKEN.matcher(text(block));
                while (m.find())
                    if (!m.group(1).equals("#") && !m.group(1).equals("/")) columns.add(m.group(2));
                content.appendChild(block);
            }
            body.removeChild(blocks.get(start));
            body.removeChild(blocks.get(end));
            loops.add(new Loop(name, false, List.copyOf(columns)));
        }
    }

    /**
     * {#x}…{/x} in one text run: drop the markers; drop the whole section when it has no variable
     * inside.
     */
    static String dropSections(String s) {
        var m = Pattern.compile("\\{#([A-Za-z_][A-Za-z0-9_]*)}(.*?)\\{/\\1}").matcher(s);
        StringBuilder out = new StringBuilder();
        while (m.find())
            m.appendReplacement(
                    out,
                    Matcher.quoteReplacement(TOKEN.matcher(m.group(2)).find() ? m.group(2) : ""));
        m.appendTail(out);
        return out.toString().replaceAll("\\{[#/][A-Za-z_][A-Za-z0-9_]*}", "");
    }

    // ---------------------------------------------------------------- sweep {key} / {%key}

    static LinkedHashMap<String, Boolean> sweep(
            Document doc,
            List<Loop> loops,
            Function<String, String> labelOf,
            Function<String, String> nameOf) {
        LinkedHashMap<String, Boolean> scalars = new LinkedHashMap<>();
        var runs = doc.getElementsByTagNameNS(W, "r");
        List<Element> list = new ArrayList<>();
        for (int i = 0; i < runs.getLength(); i++) list.add((Element) runs.item(i));
        // a run holding text plus tabs / breaks: one run per child first
        // (same formatting), so a variable never swallows a tab
        for (var r : List.copyOf(list)) {
            var parts = children(r).stream().filter(c -> !is(c, "rPr")).toList();
            if (parts.size() < 2
                    || parts.stream()
                            .noneMatch(c -> is(c, "t") && TOKEN.matcher(c.getTextContent()).find()))
                continue;
            Element rPr = child(r, "rPr");
            for (var part : parts) {
                var single = el(doc, "r");
                if (rPr != null) single.appendChild(rPr.cloneNode(true));
                single.appendChild(part);
                r.getParentNode().insertBefore(single, r);
                list.add(single);
            }
            r.getParentNode().removeChild(r);
            list.remove(r);
        }
        for (var r : list) {
            var t = child(r, "t");
            if (t == null || !TOKEN.matcher(t.getTextContent()).find()) continue;
            Element rPr = child(r, "rPr");
            String group = repeatOf(r);
            // the repeat tag carries the Word name;
            // children are named from the placeholder key of their group
            String groupKey =
                    group == null
                            ? null
                            : loops.stream()
                                    .filter(l -> !l.table() && nameOf.apply(l.name()).equals(group))
                                    .map(Loop::name)
                                    .findFirst()
                                    .orElse(group);
            String value = t.getTextContent();
            Matcher m = TOKEN.matcher(value);
            int last = 0;
            Node parent = r.getParentNode();
            while (m.find()) {
                if (m.start() > last)
                    parent.insertBefore(
                            SdtBuilder.run(doc, value.substring(last, m.start()), rPr), r);
                String key = m.group(2);
                if (!m.group(1).equals("#") && !m.group(1).equals("/")) {
                    String path = groupKey == null ? key : groupKey + "." + key,
                            name = nameOf.apply(path);
                    parent.insertBefore(
                            SdtBuilder.inlineText(
                                    doc,
                                    "kltn:" + name,
                                    labelOf.apply(path),
                                    "[" + name + "]",
                                    rPr),
                            r);
                    if (group == null)
                        scalars.merge(key, m.group(1).equals("%"), Boolean::logicalOr);
                }
                last = m.end();
            }
            if (last < value.length())
                parent.insertBefore(SdtBuilder.run(doc, value.substring(last), rPr), r);
            parent.removeChild(r);
        }
        return scalars;
    }

    private static String repeatOf(Element e) {
        for (Node n = e.getParentNode(); n instanceof Element p; n = p.getParentNode()) {
            if (is(p, "sdt")) {
                String tag = val(child(child(p, "sdtPr"), "tag"));
                if (tag != null && tag.startsWith("kltn:repeat:"))
                    return tag.substring("kltn:repeat:".length());
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- helpers

    private static List<Element> paragraphs(Document doc) {
        var ps = doc.getElementsByTagNameNS(W, "p");
        List<Element> out = new ArrayList<>();
        for (int i = 0; i < ps.getLength(); i++) out.add((Element) ps.item(i));
        return out;
    }

    private static List<Node> textNodes(Element e) {
        var ts = e.getElementsByTagNameNS(W, "t");
        List<Node> out = new ArrayList<>();
        for (int i = 0; i < ts.getLength(); i++) out.add(ts.item(i));
        return out;
    }

    private static String text(Element e) {
        StringBuilder sb = new StringBuilder();
        for (var t : textNodes(e)) sb.append(t.getTextContent());
        return sb.toString();
    }
}
