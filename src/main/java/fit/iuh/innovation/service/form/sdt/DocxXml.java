package fit.iuh.innovation.service.form.sdt;

import fit.iuh.shared.exception.MarkerTemplateValidationException;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.OutputKeys;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.xml.sax.InputSource;

/**
 * Minimal, lossless DOCX package wrapper for engine v3. Parts are kept as raw bytes; only parts
 * that were parsed AND marked changed are re-serialised, so everything the engine does not touch is
 * written back byte-for-byte.
 */
public final class DocxXml {
    public static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    public static final String W14 = "http://schemas.microsoft.com/office/word/2010/wordml";
    public static final String W15 = "http://schemas.microsoft.com/office/word/2012/wordml";
    public static final String MC = "http://schemas.openxmlformats.org/markup-compatibility/2006";
    public static final String DOCUMENT = "word/document.xml";
    public static final String STYLES = "word/styles.xml";

    private static final int MAX_DOCX = 32 * 1024 * 1024;
    private static final int MAX_EXPANDED = 128 * 1024 * 1024;
    private static final int MAX_ENTRIES = 4096;

    private final LinkedHashMap<String, byte[]> entries = new LinkedHashMap<>();
    private final Map<String, Document> parsed = new HashMap<>();
    private final Set<String> changed = new HashSet<>();

    private DocxXml() {}

    public static DocxXml open(byte[] bytes) {
        if (bytes == null || bytes.length == 0 || bytes.length > MAX_DOCX)
            throw fail("File DOCX phải có dữ liệu và không vượt quá 32 MB.");
        var pkg = new DocxXml();
        long expanded = 0;
        try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            for (ZipEntry e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                if (e.isDirectory()) continue;
                if (pkg.entries.containsKey(e.getName()) || pkg.entries.size() >= MAX_ENTRIES)
                    throw fail("Cấu trúc ZIP trùng lặp hoặc quá nhiều thành phần.");
                byte[] content =
                        zip.readNBytes(
                                (int) Math.min(Integer.MAX_VALUE - 8, MAX_EXPANDED - expanded + 1));
                expanded += content.length;
                if (expanded > MAX_EXPANDED) throw fail("DOCX sau giải nén quá lớn.");
                pkg.entries.put(e.getName(), content);
            }
        } catch (MarkerTemplateValidationException ex) {
            throw ex;
        } catch (Exception ex) {
            throw fail("File không phải DOCX hợp lệ.");
        }
        if (!pkg.entries.containsKey("[Content_Types].xml") || !pkg.entries.containsKey(DOCUMENT))
            throw fail("Thiếu thành phần bắt buộc của DOCX.");
        return pkg;
    }

    public boolean has(String part) {
        return entries.containsKey(part);
    }

    public List<String> storyParts() {
        return entries.keySet().stream()
                .filter(n -> n.equals(DOCUMENT) || n.matches("word/(header|footer)\\d*\\.xml"))
                .sorted(
                        Comparator.comparing((String n) -> !n.equals(DOCUMENT))
                                .thenComparing(n -> n))
                .toList();
    }

    public Document doc(String part) {
        return parsed.computeIfAbsent(
                part,
                p -> {
                    byte[] raw = entries.get(p);
                    if (raw == null) throw fail("Thiếu thành phần " + p);
                    return parse(raw, p);
                });
    }

    public void markChanged(String part) {
        changed.add(part);
    }

    /** Adds or replaces a raw (binary) part such as word/media/x.png. */
    public void put(String part, byte[] data) {
        entries.put(part, data);
        parsed.remove(part);
        changed.remove(part);
    }

    /** Relationship part of a story part, e.g. word/_rels/document.xml.rels. */
    public static String relsOf(String part) {
        int slash = part.lastIndexOf('/');
        return part.substring(0, slash + 1) + "_rels/" + part.substring(slash + 1) + ".rels";
    }

    /**
     * Parses a standalone XML fragment (with its own namespace declarations) and imports it into
     * {@code d}.
     */
    public static Element fragment(Document d, String xml) {
        return (Element)
                d.importNode(
                        parse(xml.getBytes(java.nio.charset.StandardCharsets.UTF_8), "fragment")
                                .getDocumentElement(),
                        true);
    }

    public byte[] write() {
        try (var out = new ByteArrayOutputStream();
                var zip = new ZipOutputStream(out)) {
            for (var e : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(e.getKey()));
                zip.write(
                        changed.contains(e.getKey())
                                ? serialise(parsed.get(e.getKey()))
                                : e.getValue());
                zip.closeEntry();
            }
            zip.finish();
            return out.toByteArray();
        } catch (Exception ex) {
            throw fail("Không ghi được DOCX: " + ex.getMessage());
        }
    }

    // ---------- DOM helpers ----------

    public static boolean is(Node n, String local) {
        return n instanceof Element e
                && W.equals(e.getNamespaceURI())
                && local.equals(e.getLocalName());
    }

    public static List<Element> children(Element e) {
        List<Element> out = new ArrayList<>();
        for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling())
            if (n instanceof Element c) out.add(c);
        return out;
    }

    public static List<Element> children(Element e, String local) {
        return children(e).stream().filter(c -> is(c, local)).toList();
    }

    public static Element child(Element e, String local) {
        if (e == null) return null;
        for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling())
            if (is(n, local)) return (Element) n;
        return null;
    }

    public static Element childNs(Element e, String ns, String local) {
        if (e == null) return null;
        for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling())
            if (n instanceof Element c
                    && ns.equals(c.getNamespaceURI())
                    && local.equals(c.getLocalName())) return c;
        return null;
    }

    public static String val(Element e) {
        if (e == null) return null;
        String v = e.getAttributeNS(W, "val");
        return v.isEmpty() ? null : v;
    }

    public static Element el(Document d, String local) {
        return d.createElementNS(W, "w:" + local);
    }

    public static Element el(Document d, String local, String value) {
        var e = el(d, local);
        e.setAttributeNS(W, "w:val", value);
        return e;
    }

    /** Visible text of an element (w:t, w:tab as \t, w:br as \n), skipping deleted revisions. */
    public static String text(Element e) {
        var sb = new StringBuilder();
        text(e, sb);
        return sb.toString();
    }

    private static void text(Element e, StringBuilder sb) {
        if (is(e, "del") || is(e, "moveFrom") || is(e, "instrText")) return;
        if (MC.equals(e.getNamespaceURI()) && "AlternateContent".equals(e.getLocalName())) {
            Element fallback = childNs(e, MC, "Fallback");
            Element choice = childNs(e, MC, "Choice");
            Element branch = choice != null ? choice : fallback;
            if (branch != null) text(branch, sb);
            return;
        }
        if (is(e, "t")) {
            sb.append(e.getTextContent());
            return;
        }
        if (is(e, "tab")) {
            sb.append('\t');
            return;
        }
        if (is(e, "br") || is(e, "cr")) {
            sb.append('\n');
            return;
        }
        for (var c : children(e)) text(c, sb);
    }

    public static MarkerTemplateValidationException fail(String message) {
        return new MarkerTemplateValidationException(message);
    }

    private static Document parse(byte[] raw, String part) {
        try {
            var f = DocumentBuilderFactory.newInstance();
            f.setNamespaceAware(true);
            f.setXIncludeAware(false);
            f.setExpandEntityReferences(false);
            f.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            f.setFeature("http://xml.org/sax/features/external-general-entities", false);
            f.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            var b = f.newDocumentBuilder();
            b.setErrorHandler(null);
            return b.parse(new InputSource(new ByteArrayInputStream(raw)));
        } catch (Exception ex) {
            throw fail("XML không hợp lệ trong " + part);
        }
    }

    private static byte[] serialise(Document d) throws Exception {
        var tf = TransformerFactory.newInstance();
        tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
        tf.setAttribute(XMLConstants.ACCESS_EXTERNAL_STYLESHEET, "");
        var t = tf.newTransformer();
        t.setOutputProperty(OutputKeys.ENCODING, "UTF-8");
        t.setOutputProperty(OutputKeys.STANDALONE, "yes");
        d.setXmlStandalone(true);
        var out = new ByteArrayOutputStream();
        t.transform(new DOMSource(d), new StreamResult(out));
        return out.toByteArray();
    }
}
