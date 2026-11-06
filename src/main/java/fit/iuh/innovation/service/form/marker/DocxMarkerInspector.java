package fit.iuh.innovation.service.form.marker;

import fit.iuh.shared.exception.MarkerTemplateValidationException;
import org.w3c.dom.*;
import org.xml.sax.InputSource;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.*;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.ZipInputStream;

/** Reads explicit markers for validation only. No inference, rewriting or POI round trip. */
public final class DocxMarkerInspector {
    public static final String W = "http://schemas.openxmlformats.org/wordprocessingml/2006/main";
    private static final String MC = "http://schemas.openxmlformats.org/markup-compatibility/2006";
    private static final Set<String> SUPPORTED = Set.of(W,
            "http://schemas.microsoft.com/office/word/2010/wordml",
            "http://schemas.microsoft.com/office/word/2010/wordprocessingShape",
            "http://schemas.openxmlformats.org/drawingml/2006/main",
            "http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing");
    private static final Pattern TOKEN = Pattern.compile("\\{\\{([^{}]+)}}");
    private static final Pattern NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
    private static final int MAX_EXPANDED = 128 * 1024 * 1024;
    private static final int MAX_XML = 24 * 1024 * 1024;

    public record Occurrence(String part, Element paragraph, Element row, int offset,
                             String name, String kind, String column, String option, String datePart) {}

    public List<Occurrence> inspect(byte[] bytes) {
        if (bytes.length == 0 || bytes.length > 32 * 1024 * 1024) fail("File DOCX phải có dữ liệu và không vượt quá 32 MB.");
        List<Occurrence> markers = new ArrayList<>();
        Set<String> entries = new HashSet<>();
        int expanded = 0;
        int xmlSize = 0;
        try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                if (!entries.add(entry.getName()) || entries.size() > 4096) fail("Cấu trúc ZIP trùng lặp hoặc quá nhiều thành phần.");
                byte[] content = zip.readNBytes(MAX_EXPANDED - expanded + 1);
                expanded += content.length;
                if (expanded > MAX_EXPANDED) fail("DOCX sau giải nén quá lớn.");
                if (!entry.getName().matches("word/(document|header\\d*|footer\\d*)\\.xml")) continue;
                xmlSize += content.length;
                if (xmlSize > MAX_XML) fail("Nội dung XML của DOCX quá lớn.");
                var factory = DocumentBuilderFactory.newInstance();
                factory.setNamespaceAware(true);
                factory.setXIncludeAware(false);
                factory.setExpandEntityReferences(false);
                factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
                factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
                factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
                var builder = factory.newDocumentBuilder();
                builder.setErrorHandler(new org.xml.sax.helpers.DefaultHandler() {
                    @Override public void fatalError(org.xml.sax.SAXParseException e) throws org.xml.sax.SAXException { throw e; }
                });
                var doc = builder.parse(new InputSource(new ByteArrayInputStream(content)));
                if (!W.equals(doc.getDocumentElement().getNamespaceURI())) fail("Không hỗ trợ namespace OpenXML trong " + entry.getName());
                List<Element> paragraphs = new ArrayList<>();
                collectParagraphs(doc.getDocumentElement(), paragraphs);
                for (var paragraph : paragraphs) parseMarkers(entry.getName(), paragraph, markers);
            }
        } catch (MarkerTemplateValidationException e) { throw e; }
        catch (Exception e) { throw new MarkerTemplateValidationException("File không phải DOCX/OpenXML hợp lệ."); }
        if (!entries.contains("[Content_Types].xml") || !entries.contains("word/document.xml")) fail("Thiếu thành phần bắt buộc của DOCX.");
        return markers;
    }

    static boolean is(Element e, String name) { return W.equals(e.getNamespaceURI()) && name.equals(e.getLocalName()); }
    static List<Element> children(Element e) {
        List<Element> result = new ArrayList<>();
        for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) if (n instanceof Element child) result.add(child);
        return result;
    }
    static Element alternate(Element e) {
        Element fallback = null;
        for (var branch : children(e)) {
            if (!MC.equals(branch.getNamespaceURI())) continue;
            if ("Fallback".equals(branch.getLocalName())) fallback = branch;
            if ("Choice".equals(branch.getLocalName()) && Arrays.stream(branch.getAttribute("Requires").split("\\s+"))
                    .filter(s -> !s.isBlank()).allMatch(prefix -> SUPPORTED.contains(Objects.toString(branch.lookupNamespaceURI(prefix), "")))) return branch;
        }
        return fallback;
    }
    static void collectParagraphs(Element e, List<Element> result) {
        if (is(e, "del") || is(e, "moveFrom")) return;
        if (MC.equals(e.getNamespaceURI()) && "AlternateContent".equals(e.getLocalName())) {
            var branch = alternate(e);
            if (branch != null) collectParagraphs(branch, result);
            return;
        }
        if (is(e, "p")) result.add(e);
        for (var c : children(e)) collectParagraphs(c, result);
    }
    static void text(Element e, Element root, StringBuilder result) {
        if (e != root && is(e, "p") || is(e, "pPr") || is(e, "rPr") || is(e, "sectPr") || is(e, "del") || is(e, "moveFrom")) return;
        if (MC.equals(e.getNamespaceURI()) && "AlternateContent".equals(e.getLocalName())) {
            var branch = alternate(e);
            if (branch != null) text(branch, root, result);
            return;
        }
        if (is(e, "t")) { result.append(e.getTextContent()); return; }
        if (is(e, "tab")) { result.append('\t'); return; }
        if (is(e, "br") || is(e, "cr")) { result.append('\n'); return; }
        for (var c : children(e)) text(c, root, result);
    }
    private static Element row(Element p) {
        for (Node n = p.getParentNode(); n instanceof Element e; n = n.getParentNode()) if (is(e, "tr")) return e;
        return null;
    }
    static void parseMarkers(String part, Element p, List<Occurrence> result) {
        StringBuilder value = new StringBuilder();
        text(p, p, value);
        String content = value.toString();
        var matcher = TOKEN.matcher(content);
        while (matcher.find()) {
            String body = matcher.group(1);
            String[] pieces = body.split(":", -1);
            String name = body, kind = "value", column = null, option = null, datePart = null;
            if (pieces.length > 1) {
                name = pieces[1];
                if (pieces.length == 2 && pieces[0].equals("sig")) kind = "signature";
                else if ((pieces.length == 2 || pieces.length == 3) && pieces[0].equals("check")) { kind = "check"; if (pieces.length == 3) option = pieces[2]; }
                else if (pieces.length == 3 && pieces[0].equals("date") && Set.of("day", "month", "year").contains(pieces[2])) { kind = "date"; datePart = pieces[2]; }
                else if (pieces.length == 2 && pieces[0].equals("#table")) kind = "tableStart";
                else if (pieces.length == 2 && pieces[0].equals("/table")) kind = "tableEnd";
                else fail("Marker không được hỗ trợ: " + matcher.group());
            } else if (body.matches("[A-Za-z_][A-Za-z0-9_]*\\.[A-Za-z_][A-Za-z0-9_]*")) {
                name = body.substring(0, body.indexOf('.'));
                column = body.substring(body.indexOf('.') + 1);
            }
            if (!NAME.matcher(name).matches() || option != null && !NAME.matcher(option).matches()) fail("Tên marker không hợp lệ: " + matcher.group());
            result.add(new Occurrence(part, p, row(p), matcher.start(), name, kind, column, option, datePart));
        }
        String remaining = TOKEN.matcher(content).replaceAll("");
        if (remaining.contains("{{") || remaining.contains("}}")) fail("Marker chưa đóng trong " + part);
    }
    private static void fail(String message) { throw new MarkerTemplateValidationException(message); }
}
