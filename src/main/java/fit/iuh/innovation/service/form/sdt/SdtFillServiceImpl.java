package fit.iuh.innovation.service.form.sdt;

import static fit.iuh.innovation.service.form.sdt.DocxXml.*;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.service.form.marker.MarkerValueValidator;
import fit.iuh.innovation.service.form.sdt.SdtInspector.Kind;
import fit.iuh.innovation.service.form.sdt.SdtInspector.SdtInfo;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;
import javax.imageio.ImageIO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * Engine v3 document generation: fills content controls tagged {@code kltn:*} without touching
 * anything else. Run formatting of the control content is kept (the value inherits the font/size
 * the template author chose).
 */
@Service
@RequiredArgsConstructor
public class SdtFillServiceImpl implements SdtFillService {
    static final String WP =
            "http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing";
    static final String A = "http://schemas.openxmlformats.org/drawingml/2006/main";
    static final String PIC = "http://schemas.openxmlformats.org/drawingml/2006/picture";
    static final String R = "http://schemas.openxmlformats.org/officeDocument/2006/relationships";
    static final String REL = "http://schemas.openxmlformats.org/package/2006/relationships";
    static final String CT = "http://schemas.openxmlformats.org/package/2006/content-types";
    static final String IMAGE_REL =
            "http://schemas.openxmlformats.org/officeDocument/2006/relationships/image";
    static final long EMU_PER_PT = 12700L;
    static final double DEFAULT_SIGNATURE_WIDTH_PT = 150;

    private final SdtTemplateValidator templates;
    private final MarkerValueValidator values;
    private final SdtInspector inspector;

    /**
     * @param removeControls true for the final official document (content controls are unwrapped so
     *     the output is plain Word text); false keeps controls so the file can be re-filled.
     */
    public byte[] fill(
            byte[] compiled,
            List<MarkerFieldSchema> fields,
            Map<String, Object> input,
            boolean missingIsError,
            boolean removeControls) {
        return fill(compiled, fields, input, missingIsError, removeControls, true);
    }

    @Override
    public byte[] fill(
            byte[] compiled,
            List<MarkerFieldSchema> fields,
            Map<String, Object> input,
            boolean missingIsError,
            boolean removeControls,
            boolean requireFilled) {
        var schema = templates.validate(compiled, compiled, fields);
        var data = input == null ? Map.<String, Object>of() : input;
        values.validate(schema, data, missingIsError, requireFilled);
        Map<String, MarkerFieldSchema> byName = new LinkedHashMap<>();
        schema.forEach(f -> byName.put(f.name(), f));
        try {
            var pkg = DocxXml.open(compiled);
            var ids = new DrawingIds();
            for (String part : pkg.storyParts()) {
                Document doc = pkg.doc(part);
                ids.scan(doc);
                boolean touched = expandRepeats(pkg, part, doc, byName, data, ids);
                touched |= expandTables(pkg, part, doc, byName, data, ids);
                for (var c :
                        inspector.inspect(pkg).stream()
                                .filter(c -> c.part().equals(part))
                                .toList()) {
                    if (c.kind() == Kind.TABLE
                            || c.kind() == Kind.COLUMN
                            || c.kind() == Kind.REPEAT
                            || SdtInspector.groupKey(c.element()) != null) continue;
                    var field = byName.get(c.key());
                    if (field == null) continue;
                    fillControl(pkg, part, c, field, data.get(field.name()), ids);
                    touched = true;
                }
                if (removeControls) touched |= unwrapAll(doc);
                if (touched) pkg.markChanged(part);
            }
            OoxmlRepair.repair(pkg); // templates saved before the repair existed still open in Word
            if (removeControls)
                TableCellAlignment.apply(
                        pkg); // văn bản chính thức: ô bảng căn trái thay vì căn đều
            byte[] out = pkg.write();
            if (removeControls && !inspector.inspect(out).isEmpty())
                throw fail("File xuất còn biến chưa được điền.");
            return out;
        } catch (MarkerTemplateValidationException e) {
            throw e;
        } catch (Exception e) {
            throw fail("Không điền được DOCX: " + e.getMessage());
        }
    }

    private boolean expandRepeats(
            DocxXml pkg,
            String part,
            Document doc,
            Map<String, MarkerFieldSchema> byName,
            Map<String, Object> data,
            DrawingIds ids)
            throws Exception {
        var wrappers =
                inspector.inspect(pkg).stream()
                        .filter(c -> c.part().equals(part) && c.kind() == Kind.REPEAT)
                        .toList();
        if (wrappers.isEmpty()) return false;
        var numbering = new RepeatNumbering(pkg);
        for (var info : wrappers) {
            var field = byName.get(info.key());
            var original = info.element();
            Object raw = data.get(field.name());
            List<?> items = raw instanceof List<?> list ? list : List.of();
            for (Object item : items) {
                Map<?, ?> values = item instanceof Map<?, ?> map ? map : Map.of();
                var clone = (Element) original.cloneNode(true);
                ids.refresh(clone);
                numbering.restart(clone);
                var nodes = clone.getElementsByTagNameNS(W, "sdt");
                List<Element> controls = new ArrayList<>();
                for (int i = 0; i < nodes.getLength(); i++) controls.add((Element) nodes.item(i));
                for (var node : controls) {
                    var control = SdtInspector.describe(part, node);
                    if (control == null || control.kind() == Kind.REPEAT) continue;
                    var childField =
                            field.columns().stream()
                                    .filter(f -> f.name().equals(control.key()))
                                    .findFirst()
                                    .orElse(null);
                    if (childField != null)
                        fillControl(
                                pkg, part, control, childField, values.get(childField.name()), ids);
                }
                original.getParentNode().insertBefore(clone, original);
            }
            original.getParentNode().removeChild(original);
        }
        return !wrappers.isEmpty();
    }

    /**
     * Give each repeated item its own list instances, keeping list definitions and indentation
     * intact.
     */
    private static final class RepeatNumbering {
        private static final String PART = "word/numbering.xml";
        private final DocxXml pkg;
        private final Document numbering;
        private final Map<String, Element> definitions = new HashMap<>();
        private int nextId;

        RepeatNumbering(DocxXml pkg) {
            this.pkg = pkg;
            numbering = pkg.has(PART) ? pkg.doc(PART) : null;
            if (numbering == null) return;
            for (var num : children(numbering.getDocumentElement(), "num")) {
                String id = num.getAttributeNS(W, "numId");
                definitions.put(id, num);
                nextId = Math.max(nextId, Integer.parseInt(id));
            }
        }

        void restart(Element item) {
            if (numbering == null) return;
            Map<String, Element> instances = new HashMap<>();
            var properties = item.getElementsByTagNameNS(W, "numPr");
            for (int i = 0; i < properties.getLength(); i++) {
                var pr = (Element) properties.item(i);
                var ref = child(pr, "numId");
                String id = val(ref);
                var source = definitions.get(id);
                if (source == null || "0".equals(id)) continue;
                var instance = instances.get(id);
                if (instance == null) {
                    instance = (Element) source.cloneNode(true);
                    instance.setAttributeNS(W, "w:numId", Integer.toString(++nextId));
                    var root = numbering.getDocumentElement();
                    root.insertBefore(instance, child(root, "numIdMacAtCleanup"));
                    instances.put(id, instance);
                }
                String level = Optional.ofNullable(val(child(pr, "ilvl"))).orElse("0");
                Element override = null;
                for (var candidate : children(instance, "lvlOverride"))
                    if (level.equals(candidate.getAttributeNS(W, "ilvl"))) override = candidate;
                if (override == null) {
                    override = el(numbering, "lvlOverride");
                    override.setAttributeNS(W, "w:ilvl", level);
                    instance.appendChild(override);
                }
                if (child(override, "startOverride") == null) {
                    String start = "1";
                    String abstractId = val(child(source, "abstractNumId"));
                    for (var abstractNum :
                            children(numbering.getDocumentElement(), "abstractNum")) {
                        if (!abstractNum.getAttributeNS(W, "abstractNumId").equals(abstractId))
                            continue;
                        for (var lvl : children(abstractNum, "lvl"))
                            if (level.equals(lvl.getAttributeNS(W, "ilvl")))
                                start = Optional.ofNullable(val(child(lvl, "start"))).orElse("1");
                    }
                    override.insertBefore(
                            el(numbering, "startOverride", start), override.getFirstChild());
                }
                ref.setAttributeNS(W, "w:val", instance.getAttributeNS(W, "numId"));
                pkg.markChanged(PART);
            }
        }
    }

    // ------------------------------------------------------------------ tables

    private boolean expandTables(
            DocxXml pkg,
            String part,
            Document doc,
            Map<String, MarkerFieldSchema> byName,
            Map<String, Object> data,
            DrawingIds ids) {
        boolean touched = false;
        var all = doc.getElementsByTagNameNS(W, "sdt");
        List<Element> wrappers = new ArrayList<>();
        for (int i = 0; i < all.getLength(); i++) {
            var sdt = (Element) all.item(i);
            var info = SdtInspector.describe(part, sdt);
            if (info != null && info.kind() == Kind.TABLE) wrappers.add(sdt);
        }
        for (var wrapper : wrappers) {
            var info = SdtInspector.describe(part, wrapper);
            var field = byName.get(info.tableKey());
            var content = child(wrapper, "sdtContent");
            List<Element> prototypes = content == null ? List.of() : children(content, "tr");
            Object raw = field == null ? null : data.get(field.name());
            List<?> rows = raw instanceof List<?> list ? list : List.of();
            Node parent = wrapper.getParentNode();
            for (Object rawRow : rows) {
                Map<?, ?> row = rawRow instanceof Map<?, ?> m ? m : Map.of();
                for (var proto : prototypes) {
                    var clone = (Element) proto.cloneNode(true);
                    ids.refresh(clone);
                    fillRow(pkg, clone, part, field, row);
                    parent.insertBefore(clone, wrapper);
                }
            }
            parent.removeChild(wrapper);
            touched = true;
        }
        return touched;
    }

    private void fillRow(
            DocxXml pkg, Element tr, String part, MarkerFieldSchema table, Map<?, ?> row) {
        var nodes = tr.getElementsByTagNameNS(W, "sdt");
        List<Element> cells = new ArrayList<>();
        for (int i = 0; i < nodes.getLength(); i++) cells.add((Element) nodes.item(i));
        for (var sdt : cells) {
            var info = SdtInspector.describe(part, sdt);
            if (info == null || info.kind() != Kind.COLUMN || table == null) continue;
            var column =
                    table.columns().stream()
                            .filter(c -> c.name().equals(info.column()))
                            .findFirst()
                            .orElse(null);
            if (column == null) continue;
            if ("file".equals(column.type())) setFileLink(pkg, part, sdt, row.get(column.name()));
            else setText(sdt, format(column, row.get(column.name())));
        }
    }

    // ------------------------------------------------------------------ scalar controls

    private void fillControl(
            DocxXml pkg,
            String part,
            SdtInfo c,
            MarkerFieldSchema field,
            Object raw,
            DrawingIds ids)
            throws Exception {
        Element sdt = c.element();
        if (c.kind() == Kind.OPTION) {
            setChecked(sdt, selected(field, raw, c.option()));
            return;
        }
        switch (field.type()) {
            case "signature", "image" -> {
                if (MarkerValueValidator.empty(raw)) setText(sdt, "");
                else setImage(pkg, part, sdt, field, String.valueOf(raw), ids);
            }
            case "checkbox" -> {
                if ("checkbox".equals(c.controlType())) setChecked(sdt, Boolean.TRUE.equals(raw));
                else setText(sdt, Boolean.TRUE.equals(raw) ? "☒" : "☐");
            }
            case "file" -> setFileLink(pkg, part, sdt, raw);
            default -> {
                String shown = "date".equals(field.type()) ? datePart(sdt) : null;
                setText(
                        sdt,
                        shown == null || MarkerValueValidator.empty(raw)
                                ? format(field, raw)
                                : LocalDate.parse(String.valueOf(raw))
                                        .format(DateTimeFormatter.ofPattern(shown)));
            }
        }
    }

    /** Date controls showing a single part ("ngày … tháng … năm …" lines): dd, MM or yyyy. */
    static String datePart(Element sdt) {
        String format = val(child(child(child(sdt, "sdtPr"), "date"), "dateFormat"));
        return format != null && Set.of("dd", "MM", "yyyy").contains(format) ? format : null;
    }

    static boolean selected(MarkerFieldSchema field, Object raw, String optionKey) {
        if (raw == null) return false;
        int idx = field.optionKeys() == null ? -1 : field.optionKeys().indexOf(optionKey);
        String label = idx >= 0 && field.options() != null ? field.options().get(idx) : optionKey;
        if (raw instanceof Collection<?> list)
            return list.stream()
                    .map(String::valueOf)
                    .anyMatch(v -> v.equals(optionKey) || v.equals(label));
        String v = String.valueOf(raw);
        return v.equals(optionKey) || v.equals(label);
    }

    static String format(MarkerFieldSchema field, Object raw) {
        if (MarkerValueValidator.empty(raw)) return "";
        String text = String.valueOf(raw);
        return switch (field.type()) {
            case "date" ->
                    LocalDate.parse(text)
                            .format(
                                    DateTimeFormatter.ofPattern(
                                            field.format() == null
                                                    ? "dd/MM/yyyy"
                                                    : field.format()));
            case "number", "currency" -> {
                var symbols = new DecimalFormatSymbols(Locale.of("vi", "VN"));
                yield new DecimalFormat(
                                field.format() == null
                                        ? (field.source() != null
                                                        && "score".equals(field.source().kind())
                                                ? "0.0"
                                                : "#,##0.##")
                                        : field.format(),
                                symbols)
                        .format(new BigDecimal(text));
            }
            case "select", "radio" -> {
                int idx = field.optionKeys() == null ? -1 : field.optionKeys().indexOf(text);
                yield idx >= 0 ? field.options().get(idx) : text;
            }
            case "checkbox" ->
                    raw instanceof Collection<?> list
                            ? String.join(", ", list.stream().map(String::valueOf).toList())
                            : text;
            default -> text;
        };
    }

    // ------------------------------------------------------------------ content writers

    static void setFileLink(DocxXml pkg, String part, Element sdt, Object raw) {
        List<?> files =
                raw instanceof List<?> list
                        ? list
                        : raw instanceof Map<?, ?> ? List.of(raw) : List.of();
        setText(sdt, "");
        var content = child(sdt, "sdtContent");
        if (content == null) return;
        var paragraph = child(content, "p");
        var host = paragraph == null ? content : paragraph;
        var prototype = child(host, "r");
        if (prototype == null || files.isEmpty()) return;
        // Manual line breaks in a justified paragraph stretch filenames such as "Screenshot
        // (1).png".
        // Inline controls inherit the outer paragraph; block controls carry their own paragraph.
        var fileParagraph = paragraph == null ? ancestor(sdt, W, "p") : paragraph;
        if (fileParagraph != null) {
            var pPr = child(fileParagraph, "pPr");
            if (pPr == null) {
                pPr = el(sdt.getOwnerDocument(), "pPr");
                fileParagraph.insertBefore(pPr, fileParagraph.getFirstChild());
            }
            var alignment = child(pPr, "jc");
            if (alignment == null) {
                alignment = el(sdt.getOwnerDocument(), "jc");
                pPr.appendChild(alignment);
            }
            alignment.setAttributeNS(W, "w:val", "left");
        }
        host.removeChild(prototype);
        var d = sdt.getOwnerDocument();
        boolean first = true;
        for (Object file : files) {
            if (!(file instanceof Map<?, ?> value)) throw fail("Tệp đính kèm không hợp lệ.");
            String name = Objects.toString(value.get("fileName"), "");
            String url = Objects.toString(value.get("fileUrl"), "");
            if (!first) {
                var separator = el(d, "r");
                separator.appendChild(el(d, "br"));
                host.appendChild(separator);
            }
            first = false;
            var run = (Element) prototype.cloneNode(true);
            child(run, "t").setTextContent(name);
            if (url.isBlank()) {
                host.appendChild(run);
                continue;
            }
            java.net.URI uri;
            try {
                uri = java.net.URI.create(url);
            } catch (IllegalArgumentException error) {
                throw fail("Liên kết tệp đính kèm không hợp lệ.");
            }
            if (!("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))
                    || uri.getHost() == null
                    || uri.getUserInfo() != null)
                throw fail("Liên kết tệp đính kèm phải dùng HTTP hoặc HTTPS.");
            var hyperlink = el(d, "hyperlink");
            hyperlink.setAttributeNS(
                    R, "r:id", addRelationship(pkg, part, url, R + "/hyperlink", true));
            hyperlink.setAttributeNS(W, "w:history", "1");
            hyperlink.appendChild(run);
            host.appendChild(hyperlink);
            var rPr = child(run, "rPr");
            if (rPr == null) {
                rPr = el(d, "rPr");
                run.insertBefore(rPr, run.getFirstChild());
            }
            var color = child(rPr, "color");
            if (color == null) {
                color = el(d, "color");
                rPr.appendChild(color);
            }
            color.setAttributeNS(W, "w:val", "0563C1");
            for (String attribute : List.of("themeColor", "themeTint", "themeShade"))
                color.removeAttributeNS(W, attribute);
            var underline = child(rPr, "u");
            if (underline == null) {
                underline = el(d, "u");
                rPr.appendChild(underline);
            }
            underline.setAttributeNS(W, "w:val", "single");
            underline.setAttributeNS(W, "w:color", "0563C1");
            for (String attribute : List.of("themeColor", "themeTint", "themeShade"))
                underline.removeAttributeNS(W, attribute);
        }
        // A hyperlink is rich content;
        // do not leave a plain-text-only restriction around it on refill exports.
        var textType = child(child(sdt, "sdtPr"), "text");
        if (textType != null) textType.getParentNode().removeChild(textType);
    }

    /**
     * Replaces the control content by {@code value}, keeping the first run's formatting and
     * paragraph props.
     */
    static void setText(Element sdt, String value) {
        var content = child(sdt, "sdtContent");
        if (content == null) return;
        var d = sdt.getOwnerDocument();
        clearPlaceholderFlag(sdt);
        Element rPr = firstRunProperties(content);
        var paragraphs = children(content, "p");
        boolean block = !paragraphs.isEmpty();
        Element host;
        if (block) {
            var first = paragraphs.getFirst();
            var pPr = child(first, "pPr");
            for (var c : children(content)) content.removeChild(c);
            host = el(d, "p");
            if (pPr != null) host.appendChild(pPr.cloneNode(true));
            content.appendChild(host);
        } else {
            for (var c : children(content)) content.removeChild(c);
            host = content;
        }
        String[] lines = value.split("\n", -1);
        var run = el(d, "r");
        if (rPr != null) run.appendChild(rPr.cloneNode(true));
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) run.appendChild(el(d, "br"));
            var t = el(d, "t");
            t.setAttributeNS("http://www.w3.org/XML/1998/namespace", "xml:space", "preserve");
            t.setTextContent(lines[i]);
            run.appendChild(t);
        }
        host.appendChild(run);
    }

    static void setChecked(Element sdt, boolean checked) {
        var pr = child(sdt, "sdtPr");
        var box = childNs(pr, W14, "checkbox");
        if (box != null) {
            var state = childNs(box, W14, "checked");
            if (state == null) {
                state = sdt.getOwnerDocument().createElementNS(W14, "w14:checked");
                box.insertBefore(state, box.getFirstChild());
            }
            state.setAttributeNS(W14, "w14:val", checked ? "1" : "0");
        }
        var content = child(sdt, "sdtContent");
        var texts = content == null ? null : content.getElementsByTagNameNS(W, "t");
        if (texts != null && texts.getLength() > 0) {
            texts.item(0).setTextContent(checked ? "☒" : "☐");
            for (int i = texts.getLength() - 1; i > 0; i--) texts.item(i).setTextContent("");
        } else {
            setText(sdt, checked ? "☒" : "☐");
        }
    }

    private void setImage(
            DocxXml pkg,
            String part,
            Element sdt,
            MarkerFieldSchema field,
            String dataUrl,
            DrawingIds ids)
            throws Exception {
        boolean png = dataUrl.startsWith("data:image/png");
        byte[] bytes = Base64.getDecoder().decode(dataUrl.substring(dataUrl.indexOf(',') + 1));
        if (bytes.length > 4 * 1024 * 1024) throw fail("Ảnh vượt quá 4 MB: " + field.name());
        var image = ImageIO.read(new ByteArrayInputStream(bytes));
        if (image == null) throw fail("Ảnh không đọc được: " + field.name());
        String ext = png ? "png" : "jpeg";
        String media = "media/kltn_" + UUID.randomUUID().toString().replace("-", "") + "." + ext;
        pkg.put("word/" + media, bytes);
        ensureContentType(pkg, ext, png ? "image/png" : "image/jpeg");
        String relId = addRelationship(pkg, part, media);

        var content = child(sdt, "sdtContent");
        clearPlaceholderFlag(sdt);
        var blips = content == null ? null : content.getElementsByTagNameNS(A, "blip");
        if (blips != null && blips.getLength() > 0) {
            // A picture frame placed by the editor
            // (inline or floating with wrap): keep its box & position.
            ((Element) blips.item(0)).setAttributeNS(R, "r:embed", relId);
            var drawing = ancestor((Element) blips.item(0), W, "drawing");
            fitIntoExtent(drawing, image.getWidth(), image.getHeight());
            return;
        }
        double widthPt =
                field.signature() != null && field.signature().widthPt() != null
                        ? field.signature().widthPt()
                        : DEFAULT_SIGNATURE_WIDTH_PT;
        long cx = Math.round(widthPt * EMU_PER_PT);
        long cy = Math.round(cx * (double) image.getHeight() / image.getWidth());
        int id = ids.next();
        String xml =
                "<w:r xmlns:w=\""
                        + W
                        + "\"><w:drawing><wp:inline xmlns:wp=\""
                        + WP
                        + "\" distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\">"
                        + "<wp:extent cx=\""
                        + cx
                        + "\" cy=\""
                        + cy
                        + "\"/><wp:docPr id=\""
                        + id
                        + "\" name=\""
                        + field.name()
                        + "\"/>"
                        + "<a:graphic xmlns:a=\""
                        + A
                        + "\"><a:graphicData uri=\""
                        + PIC
                        + "\"><pic:pic xmlns:pic=\""
                        + PIC
                        + "\">"
                        + "<pic:nvPicPr><pic:cNvPr id=\"0\" name=\""
                        + field.name()
                        + "\"/><pic:cNvPicPr/></pic:nvPicPr>"
                        + "<pic:blipFill><a:blip xmlns:r=\""
                        + R
                        + "\" r:embed=\""
                        + relId
                        + "\"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>"
                        + "<pic:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\""
                        + cx
                        + "\" cy=\""
                        + cy
                        + "\"/></a:xfrm><a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></pic:spPr>"
                        + "</pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r>";
        var run = DocxXml.fragment(sdt.getOwnerDocument(), xml);
        setText(sdt, "");
        // put the picture run where the (now empty) text run is
        var target = content.getElementsByTagNameNS(W, "r");
        var emptyRun = (Element) target.item(target.getLength() - 1);
        emptyRun.getParentNode().replaceChild(run, emptyRun);
    }

    /** Scales the picture to fit the frame the author drew, preserving the aspect ratio. */
    static void fitIntoExtent(Element drawing, int imgW, int imgH) {
        if (drawing == null) return;
        var extents = drawing.getElementsByTagNameNS(WP, "extent");
        if (extents.getLength() == 0) return;
        var extent = (Element) extents.item(0);
        long boxW = Long.parseLong(extent.getAttribute("cx")),
                boxH = Long.parseLong(extent.getAttribute("cy"));
        if (boxW <= 0 || boxH <= 0) return;
        double scale = Math.min(boxW / (double) imgW, boxH / (double) imgH);
        long cx = Math.round(imgW * scale), cy = Math.round(imgH * scale);
        extent.setAttribute("cx", Long.toString(cx));
        extent.setAttribute("cy", Long.toString(cy));
        var exts = drawing.getElementsByTagNameNS(A, "ext");
        for (int i = 0; i < exts.getLength(); i++) {
            var ext = (Element) exts.item(i);
            if (ext.hasAttribute("cx")) {
                ext.setAttribute("cx", Long.toString(cx));
                ext.setAttribute("cy", Long.toString(cy));
            }
        }
    }

    static String addRelationship(DocxXml pkg, String part, String target) {
        return addRelationship(pkg, part, target, IMAGE_REL, false);
    }

    static String addRelationship(
            DocxXml pkg, String part, String target, String type, boolean external) {
        String relsPart = relsOf(part);
        if (!pkg.has(relsPart))
            pkg.put(
                    relsPart,
                    ("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\""
                                    + REL
                                    + "\"/>")
                            .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var doc = pkg.doc(relsPart);
        Set<String> used = new HashSet<>();
        var rels = doc.getElementsByTagNameNS(REL, "Relationship");
        for (int i = 0; i < rels.getLength(); i++)
            used.add(((Element) rels.item(i)).getAttribute("Id"));
        int n = rels.getLength() + 1;
        while (used.contains("rIdKltn" + n)) n++;
        String id = "rIdKltn" + n;
        var rel = doc.createElementNS(REL, "Relationship");
        rel.setAttribute("Id", id);
        rel.setAttribute("Type", type);
        rel.setAttribute("Target", target);
        if (external) rel.setAttribute("TargetMode", "External");
        doc.getDocumentElement().appendChild(rel);
        pkg.markChanged(relsPart);
        return id;
    }

    static void ensureContentType(DocxXml pkg, String ext, String mime) {
        var doc = pkg.doc("[Content_Types].xml");
        var defaults = doc.getElementsByTagNameNS(CT, "Default");
        for (int i = 0; i < defaults.getLength(); i++)
            if (ext.equalsIgnoreCase(((Element) defaults.item(i)).getAttribute("Extension")))
                return;
        var def = doc.createElementNS(CT, "Default");
        def.setAttribute("Extension", ext);
        def.setAttribute("ContentType", mime);
        doc.getDocumentElement().insertBefore(def, doc.getDocumentElement().getFirstChild());
        pkg.markChanged("[Content_Types].xml");
    }

    // ------------------------------------------------------------------ helpers

    static Element firstRunProperties(Element content) {
        var runs = content.getElementsByTagNameNS(W, "r");
        for (int i = 0; i < runs.getLength(); i++) {
            var rPr = child((Element) runs.item(i), "rPr");
            if (rPr != null) return (Element) rPr.cloneNode(true);
        }
        var sdt = (Element) content.getParentNode();
        var own = child(child(sdt, "sdtPr"), "rPr");
        return own == null ? null : (Element) own.cloneNode(true);
    }

    static void clearPlaceholderFlag(Element sdt) {
        var pr = child(sdt, "sdtPr");
        var flag = child(pr, "showingPlcHdr");
        if (flag != null) pr.removeChild(flag);
    }

    static Element ancestor(Element e, String ns, String local) {
        for (Node n = e; n != null; n = n.getParentNode())
            if (n instanceof Element x
                    && ns.equals(x.getNamespaceURI())
                    && local.equals(x.getLocalName())) return x;
        return null;
    }

    /** Replaces every kltn content control by its content (output becomes plain Word text). */
    static boolean unwrapAll(Document doc) {
        boolean changed = false;
        while (true) {
            Element target = null;
            var all = doc.getElementsByTagNameNS(W, "sdt");
            for (int i = 0; i < all.getLength() && target == null; i++) {
                var sdt = (Element) all.item(i);
                String tag = TableClassifier.sdtTag(sdt);
                if (tag != null && tag.startsWith(VariableKeys.TAG_PREFIX)) target = sdt;
            }
            if (target == null) return changed;
            var content = child(target, "sdtContent");
            var parent = target.getParentNode();
            if (content != null) for (var c : children(content)) parent.insertBefore(c, target);
            parent.removeChild(target);
            changed = true;
        }
    }

    static final class DrawingIds {
        private int max = 1000;

        void scan(Document doc) {
            var all = doc.getElementsByTagNameNS(WP, "docPr");
            for (int i = 0; i < all.getLength(); i++) {
                try {
                    max =
                            Math.max(
                                    max,
                                    Integer.parseInt(((Element) all.item(i)).getAttribute("id")));
                } catch (NumberFormatException ignored) {
                }
            }
        }

        int next() {
            return ++max;
        }

        void refresh(Element subtree) {
            var all = subtree.getElementsByTagNameNS(WP, "docPr");
            for (int i = 0; i < all.getLength(); i++)
                ((Element) all.item(i)).setAttribute("id", Integer.toString(next()));
        }
    }
}
