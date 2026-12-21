package fit.iuh.innovation.service.form.sdt;

import static fit.iuh.innovation.service.form.sdt.DocxXml.*;

import java.util.*;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;

/**
 * Detects "data tables" in the document body and resolves their leaf header columns.
 *
 * <ul>
 *   <li>A data table has all four OUTER borders set (table borders, then table style chain incl.
 *       the default table style, then the edge cells' tcBorders). Layout tables used for national
 *       motto / signature blocks never have a full outer border and are ignored.
 *   <li>Only top-level body tables are counted (not nested tables, not headers/footers), so indices
 *       match what the user sees in the document body.
 *   <li>Multi-row headers ("Thông tin" spanning "Họ tên | Năm sinh | Quê quán") resolve to the
 *       lowest header row; vertically merged header cells (STT spanning 2 rows) take the restart
 *       cell text.
 * </ul>
 */
@Component
public class TableClassifier {
    private static final String[] SIDES = {"top", "left", "bottom", "right"};
    private static final int MAX_HEADER_ROWS = 3;

    public record Column(int gridStart, int gridSpan, String label, String key, Integer rowOffset) {
        public Column(int gridStart, int gridSpan, String label, String key) {
            this(gridStart, gridSpan, label, key, 0);
        }
    }

    public record TableAnalysis(
            int index,
            String tableKey,
            boolean dataTable,
            String borderSource,
            int rowCount,
            int gridColumns,
            int headerRows,
            Integer templateRow,
            List<Column> columns,
            boolean scanned,
            List<String> warnings,
            int templateRowCount,
            List<CellView> cells) {}

    public record CellView(
            int row,
            int gridStart,
            int gridSpan,
            int rowSpan,
            boolean continuation,
            Integer originRow,
            String text,
            String label,
            String key,
            String variableKey,
            boolean suggested,
            boolean nested) {}

    /**
     * Cell placed on the table grid. {@code origin} is the restart cell for vMerge continuations.
     */
    record Cell(Element tc, int row, int gridStart, int span, boolean vContinue, Cell origin) {
        String label() {
            return normalise(text((origin != null ? origin : this).tc()));
        }
    }

    record Row(Element tr, List<Cell> cells, String tableTag) {}

    public List<TableAnalysis> analyze(byte[] docx) {
        return analyze(DocxXml.open(docx));
    }

    public List<TableAnalysis> analyze(DocxXml pkg) {
        Document doc = pkg.doc(DOCUMENT);
        var styles = TableStyles.load(pkg);
        List<TableAnalysis> out = new ArrayList<>();
        var tables = bodyTables(doc);
        Set<String> usedKeys = new HashSet<>();
        for (var t : tables) {
            var rows = rows(t);
            String tag =
                    rows.stream()
                            .map(Row::tableTag)
                            .filter(Objects::nonNull)
                            .findFirst()
                            .orElse(null);
            if (tag != null) usedKeys.add(tag.substring(VariableKeys.TABLE_TAG_PREFIX.length()));
        }
        for (int i = 0; i < tables.size(); i++)
            out.add(analyzeTable(i, tables.get(i), styles, usedKeys));
        return out;
    }

    TableAnalysis analyzeTable(int index, Element tbl, TableStyles styles, Set<String> usedKeys) {
        var rows = rows(tbl);
        int gridColumns = gridColumns(tbl, rows);
        String borderSource = outerBorderSource(tbl, rows, styles);
        boolean data = borderSource != null && !rows.isEmpty();
        String scannedTag =
                rows.stream().map(Row::tableTag).filter(Objects::nonNull).findFirst().orElse(null);
        String key;
        if (scannedTag != null) key = scannedTag.substring(VariableKeys.TABLE_TAG_PREFIX.length());
        else {
            key = VariableKeys.unique("bang_" + (index + 1), usedKeys);
            usedKeys.add(key);
        }
        List<String> warnings = new ArrayList<>();
        int headerRows = rows.isEmpty() ? 0 : headerRows(rows);
        List<Column> headers = rows.isEmpty() ? List.of() : columns(rows, headerRows);
        Integer template = headerRows < rows.size() ? headerRows : null;
        if (scannedTag != null) {
            for (int n = 0; n < rows.size(); n++)
                if (scannedTag.equals(rows.get(n).tableTag())) {
                    template = n;
                    break;
                }
        }
        int count = template == null ? 1 : groupSize(rows, template);
        if (scannedTag != null && template != null) {
            count = 0;
            while (template + count < rows.size()
                    && scannedTag.equals(rows.get(template + count).tableTag())) count++;
        }
        var cells = cellViews(rows, headers, key, template);
        List<Column> columns;
        if (scannedTag != null) columns = keepScannedKeys(rows, headers, key);
        else if (template == null) columns = headers;
        else {
            int first = template, last = template + count;
            columns =
                    cells.stream()
                            .filter(c -> c.row() >= first && c.row() < last && c.suggested())
                            .map(
                                    c ->
                                            new Column(
                                                    c.gridStart(),
                                                    c.gridSpan(),
                                                    c.label(),
                                                    c.key(),
                                                    c.row() - first))
                            .toList();
        }
        if (scannedTag != null)
            warnings.add(
                    "Mẫu đã quét: ô giữ nguyên chỉ giữ nội dung hiện có. Muốn khôi phục chữ đã thay, hãy dùng lại Word gốc.");
        if (data && template == null)
            warnings.add("Bảng chưa có dòng dữ liệu mẫu; hệ thống sẽ thêm một dòng khi quét.");
        if (cells.stream().anyMatch(CellView::nested))
            warnings.add("Bảng có ô chứa bảng lồng; chưa hỗ trợ quét cụm chứa ô này.");
        if (template != null && count > 1)
            warnings.add(
                    "Đã gợi ý cụm "
                            + count
                            + " hàng theo ô gộp dọc. Kiểm tra phạm vi và các ô tạo biến trước khi áp dụng.");
        if (template != null && count == 1 && rows.size() > template + 1 && scannedTag == null)
            warnings.add(
                    "Chưa xác định chắc cụm nhiều hàng; mặc định một hàng. Hãy chỉnh phạm vi nếu một bản ghi có nhiều hàng.");
        return new TableAnalysis(
                index,
                key,
                data,
                borderSource,
                rows.size(),
                gridColumns,
                headerRows,
                template,
                columns,
                scannedTag != null,
                warnings,
                count,
                cells);
    }

    /** Extend only over merges originating inside this record, stopping before the next record. */
    static int groupSize(List<Row> rows, int start) {
        int end = start;
        while (end + 1 < rows.size()) {
            int last = end;
            boolean continues =
                    rows.get(end + 1).cells().stream()
                            .anyMatch(
                                    c ->
                                            c.vContinue()
                                                    && c.origin() != null
                                                    && c.origin().row() >= start
                                                    && c.origin().row() <= last);
            if (!continues) break;
            end++;
        }
        return end - start + 1;
    }

    private static List<CellView> cellViews(
            List<Row> rows, List<Column> headers, String tableKey, Integer template) {
        List<CellView> out = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        String prefix = VariableKeys.TAG_PREFIX + tableKey + ".";
        Map<Element, Integer> spans = new IdentityHashMap<>();
        for (var row : rows)
            for (var cell : row.cells())
                if (cell.vContinue() && cell.origin() != null)
                    spans.merge(
                            cell.origin().tc(), cell.row() - cell.origin().row() + 1, Math::max);
        for (var row : rows)
            for (var cell : row.cells()) {
                String content = normalise(text(cell.tc()));
                String header =
                        headers.stream()
                                .filter(
                                        c ->
                                                c.gridStart() <= cell.gridStart()
                                                        && cell.gridStart()
                                                                < c.gridStart() + c.gridSpan())
                                .map(Column::label)
                                .findFirst()
                                .orElse("");
                String rowLabel = "";
                for (var before : row.cells())
                    if (before.gridStart() < cell.gridStart()
                            && !before.vContinue()
                            && !normalise(text(before.tc())).isBlank())
                        rowLabel = normalise(text(before.tc()));
                int span = spans.getOrDefault(cell.tc(), 1);
                String label =
                        cell.row() == (template == null ? -1 : template) || span > 1
                                ? header
                                : rowLabel.isBlank() ? "" : header + " - " + rowLabel;
                var previous =
                        row.cells().stream()
                                .filter(
                                        c ->
                                                c.gridStart() + c.span() == cell.gridStart()
                                                        && !c.vContinue()
                                                        && spans.getOrDefault(c.tc(), 1) == 1)
                                .findFirst()
                                .orElse(null);
                if (span == 1
                        && previous != null
                        && !normalise(text(previous.tc())).isBlank()
                        && row.cells().stream().anyMatch(c -> spans.getOrDefault(c.tc(), 1) > 1))
                    label = header + " - " + normalise(text(previous.tc()));
                String variable = null;
                var tags = cell.tc().getElementsByTagNameNS(W, "tag");
                for (int n = 0; n < tags.getLength(); n++) {
                    String tag = val((Element) tags.item(n));
                    if (tag != null
                            && tag.startsWith(prefix)
                            && VariableKeys.isValidKey(tag.substring(prefix.length()))) {
                        variable = tag.substring(prefix.length());
                        String alias = val(child((Element) tags.item(n).getParentNode(), "alias"));
                        if (alias != null) label = alias;
                        break;
                    }
                }
                String key =
                        variable == null
                                ? VariableKeys.unique(
                                        label.isBlank()
                                                ? "o_"
                                                        + (cell.row() + 1)
                                                        + "_"
                                                        + (cell.gridStart() + 1)
                                                : VariableKeys.slug(label),
                                        keys)
                                : variable;
                if (template != null && cell.row() >= template) keys.add(key);
                boolean nested = cell.tc().getElementsByTagNameNS(W, "tbl").getLength() > 0;
                boolean suggested =
                        !nested
                                && !cell.vContinue()
                                && (variable != null || content.isBlank() && !label.isBlank());
                out.add(
                        new CellView(
                                cell.row(),
                                cell.gridStart(),
                                cell.span(),
                                span,
                                cell.vContinue(),
                                cell.origin() == null ? null : cell.origin().row(),
                                content,
                                label,
                                key,
                                variable,
                                suggested,
                                nested));
            }
        return out;
    }

    // ---------------------------------------------------------------- structure

    /** Top-level tables of the body, looking through block-level sdt / customXml wrappers. */
    public static List<Element> bodyTables(Document doc) {
        Element body = child(doc.getDocumentElement(), "body");
        List<Element> out = new ArrayList<>();
        if (body != null) collectBlockTables(body, out);
        return out;
    }

    private static void collectBlockTables(Element container, List<Element> out) {
        for (var c : children(container)) {
            if (is(c, "tbl")) out.add(c);
            else if (is(c, "sdt"))
                collectBlockTables(
                        child(c, "sdtContent") == null ? c : child(c, "sdtContent"), out);
            else if (is(c, "customXml") || is(c, "sdtContent")) collectBlockTables(c, out);
        }
    }

    /** Rows of a table including rows wrapped in row-level content controls. */
    static List<Row> rows(Element tbl) {
        List<Row> out = new ArrayList<>();
        collectRows(tbl, null, out);
        // place cells on the grid
        Map<Integer, Cell> lastByGrid = new HashMap<>();
        List<Row> placed = new ArrayList<>();
        for (int r = 0; r < out.size(); r++) {
            var row = out.get(r);
            int g = intVal(child(child(row.tr(), "trPr"), "gridBefore"), 0);
            List<Cell> cells = new ArrayList<>();
            for (var tc : cellsOf(row.tr())) {
                var tcPr = child(tc, "tcPr");
                int span = Math.max(1, intVal(child(tcPr, "gridSpan"), 1));
                var vMerge = child(tcPr, "vMerge");
                boolean cont = vMerge != null && !"restart".equals(val(vMerge));
                Cell origin = null;
                if (cont) {
                    var above = lastByGrid.get(g);
                    origin =
                            above == null
                                            || above.row() != r - 1
                                            || above.span() != span
                                            || child(child(above.tc(), "tcPr"), "vMerge") == null
                                    ? null
                                    : (above.origin() != null ? above.origin() : above);
                }
                var cell = new Cell(tc, r, g, span, cont, origin);
                cells.add(cell);
                lastByGrid.put(g, cell);
                g += span;
            }
            placed.add(new Row(row.tr(), cells, row.tableTag()));
        }
        return placed;
    }

    private static void collectRows(Element parent, String tag, List<Row> out) {
        for (var c : children(parent)) {
            if (is(c, "tr")) out.add(new Row(c, List.of(), tag));
            else if (is(c, "sdt")) {
                String own = sdtTag(c);
                String effective =
                        own != null && own.startsWith(VariableKeys.TABLE_TAG_PREFIX) ? own : tag;
                var content = child(c, "sdtContent");
                if (content != null) collectRows(content, effective, out);
            } else if (is(c, "customXml")) collectRows(c, tag, out);
        }
    }

    static List<Element> cellsOf(Element tr) {
        List<Element> out = new ArrayList<>();
        collectCells(tr, out);
        return out;
    }

    private static void collectCells(Element parent, List<Element> out) {
        for (var c : children(parent)) {
            if (is(c, "tc")) out.add(c);
            else if (is(c, "sdt") && child(c, "sdtContent") != null)
                collectCells(child(c, "sdtContent"), out);
            else if (is(c, "customXml")) collectCells(c, out);
        }
    }

    static String sdtTag(Element sdt) {
        return val(child(child(sdt, "sdtPr"), "tag"));
    }

    private static int gridColumns(Element tbl, List<Row> rows) {
        var grid = child(tbl, "tblGrid");
        int declared = grid == null ? 0 : children(grid, "gridCol").size();
        int used =
                rows.stream()
                        .mapToInt(
                                r ->
                                        r.cells().isEmpty()
                                                ? 0
                                                : r.cells().getLast().gridStart()
                                                        + r.cells().getLast().span())
                        .max()
                        .orElse(0);
        return Math.max(declared, used);
    }

    // ---------------------------------------------------------------- header

    static int headerRows(List<Row> rows) {
        int explicit = 0;
        for (var r : rows) {
            var h = child(child(r.tr(), "trPr"), "tblHeader");
            if (h == null || "false".equals(val(h)) || "0".equals(val(h))) break;
            explicit++;
        }
        if (explicit > 0 && explicit < rows.size()) return extendOverVerticalMerges(rows, explicit);
        if (rows.size() == 1) return 1;
        for (int h = 1; h <= Math.min(MAX_HEADER_ROWS, rows.size() - 1); h++) {
            var bottom = rows.get(h - 1);
            boolean leaf =
                    !bottom.cells().isEmpty()
                            && bottom.cells().stream().allMatch(c -> c.span() == 1);
            boolean nextContinues = rows.get(h).cells().stream().anyMatch(Cell::vContinue);
            if (leaf && !nextContinues) return h;
        }
        // Every row is header (no data row yet): accept the whole table when its last row is a leaf
        // row.
        var last = rows.getLast();
        if (rows.size() <= MAX_HEADER_ROWS
                && !last.cells().isEmpty()
                && last.cells().stream().allMatch(c -> c.span() == 1)) return rows.size();
        return 1;
    }

    private static int extendOverVerticalMerges(List<Row> rows, int h) {
        while (h < rows.size() - 1
                && h < MAX_HEADER_ROWS
                && rows.get(h).cells().stream().anyMatch(Cell::vContinue)) h++;
        return h;
    }

    static List<Column> columns(List<Row> rows, int headerRows) {
        var bottom = rows.get(headerRows - 1);
        List<Column> out = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        int i = 0;
        for (var cell : bottom.cells()) {
            i++;
            String label = cell.label();
            if (label.isEmpty()) label = labelAbove(rows, headerRows - 1, cell.gridStart());
            String base = label.isEmpty() ? "cot_" + i : VariableKeys.slug(label);
            String key = VariableKeys.unique(base, keys);
            keys.add(key);
            out.add(
                    new Column(
                            cell.gridStart(),
                            cell.span(),
                            label.isEmpty() ? "Cột " + i : label,
                            key));
        }
        return out;
    }

    /**
     * Re-scanning a table must not reset its columns: a column that already has a variable in the
     * prototype row keeps that variable's key (the author may have renamed it), so its label, type
     * and "required" settings still apply.
     */
    static List<Column> keepScannedKeys(List<Row> rows, List<Column> columns, String tableKey) {
        String prefix = VariableKeys.TAG_PREFIX + tableKey + ".";
        List<Column> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int offset = 0;
        for (var row : rows) {
            if (row.tableTag() == null) continue;
            for (var cell : row.cells()) {
                var tags = cell.tc().getElementsByTagNameNS(W, "tag");
                for (int n = 0; n < tags.getLength(); n++) {
                    var tag = (Element) tags.item(n);
                    String value = val(tag);
                    if (value == null || !value.startsWith(prefix)) continue;
                    String key = value.substring(prefix.length());
                    if (!VariableKeys.isValidKey(key) || !seen.add(key)) continue;
                    String alias = val(child((Element) tag.getParentNode(), "alias"));
                    String label =
                            alias != null
                                    ? alias
                                    : columns.stream()
                                            .filter(c -> c.gridStart() == cell.gridStart())
                                            .map(Column::label)
                                            .findFirst()
                                            .orElse(key);
                    result.add(new Column(cell.gridStart(), cell.span(), label, key, offset));
                }
            }
            offset++;
        }
        return result.isEmpty() ? columns : result;
    }

    private static String labelAbove(List<Row> rows, int from, int gridStart) {
        for (int r = from - 1; r >= 0; r--)
            for (var c : rows.get(r).cells())
                if (c.gridStart() <= gridStart
                        && gridStart < c.gridStart() + c.span()
                        && !c.label().isEmpty()) return c.label();
        return "";
    }

    // ---------------------------------------------------------------- borders

    static String outerBorderSource(Element tbl, List<Row> rows, TableStyles styles) {
        var tblPr = child(tbl, "tblPr");
        Boolean[] state = new Boolean[4];
        String source = "table";
        var own = child(tblPr, "tblBorders");
        for (int s = 0; s < 4; s++) state[s] = side(own, SIDES[s]);
        String styleId = val(child(tblPr, "tblStyle"));
        var styleBorders = styles.borders(styleId);
        boolean usedStyle = false;
        for (int s = 0; s < 4; s++) {
            if (state[s] == null && styleBorders != null) {
                state[s] = side(styleBorders, SIDES[s]);
                usedStyle |= state[s] != null;
            }
        }
        if (usedStyle) source = "style:" + (styleId == null ? styles.defaultStyleId() : styleId);
        boolean usedCells = false;
        for (int s = 0; s < 4; s++) {
            if (!Boolean.TRUE.equals(state[s]) && edgeCellsBordered(rows, SIDES[s])) {
                state[s] = true;
                usedCells = true;
            }
        }
        if (usedCells) source = "cells";
        for (var st : state) if (!Boolean.TRUE.equals(st)) return null;
        return source;
    }

    /** true = visible border, false = explicitly none/nil, null = not specified here. */
    static Boolean side(Element borders, String name) {
        var b = child(borders, name);
        if (b == null && "left".equals(name)) b = child(borders, "start");
        if (b == null && "right".equals(name)) b = child(borders, "end");
        if (b == null) return null;
        String v = val(b);
        return v != null && !"nil".equals(v) && !"none".equals(v);
    }

    private static boolean edgeCellsBordered(List<Row> rows, String sideName) {
        if (rows.isEmpty()) return false;
        List<Cell> edge =
                switch (sideName) {
                    case "top" -> rows.getFirst().cells();
                    case "bottom" -> rows.getLast().cells();
                    case "left" ->
                            rows.stream()
                                    .filter(r -> !r.cells().isEmpty())
                                    .map(r -> r.cells().getFirst())
                                    .toList();
                    default ->
                            rows.stream()
                                    .filter(r -> !r.cells().isEmpty())
                                    .map(r -> r.cells().getLast())
                                    .toList();
                };
        return !edge.isEmpty()
                && edge.stream()
                        .allMatch(
                                c ->
                                        Boolean.TRUE.equals(
                                                side(
                                                        child(child(c.tc(), "tcPr"), "tcBorders"),
                                                        sideName)));
    }

    // ---------------------------------------------------------------- utils

    static int intVal(Element e, int fallback) {
        try {
            String v = val(e);
            return v == null ? fallback : Integer.parseInt(v);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    static String normalise(String s) {
        return s.replace(' ', ' ').replaceAll("\\s+", " ").trim();
    }

    /** Table style borders resolved through basedOn, plus the document default table style. */
    static final class TableStyles {
        private final Map<String, Element> byId = new HashMap<>();
        private String defaultId;

        static TableStyles load(DocxXml pkg) {
            var s = new TableStyles();
            if (!pkg.has(STYLES)) return s;
            for (var style : children(pkg.doc(STYLES).getDocumentElement(), "style")) {
                if (!"table".equals(style.getAttributeNS(W, "type"))) continue;
                String id = style.getAttributeNS(W, "styleId");
                s.byId.put(id, style);
                String def = style.getAttributeNS(W, "default");
                if ("1".equals(def) || "true".equals(def)) s.defaultId = id;
            }
            return s;
        }

        String defaultStyleId() {
            return defaultId;
        }

        /** Merged outer borders for the style chain; null when nothing is declared. */
        Element borders(String styleId) {
            String id = styleId != null ? styleId : defaultId;
            Element merged = null;
            Set<String> seen = new HashSet<>();
            Map<String, Element> sides = new HashMap<>();
            while (id != null && seen.add(id)) {
                var style = byId.get(id);
                if (style == null) break;
                var b = child(child(style, "tblPr"), "tblBorders");
                if (b != null) {
                    merged = b;
                    for (var c : children(b)) sides.putIfAbsent(c.getLocalName(), c);
                }
                id = val(child(style, "basedOn"));
            }
            if (merged == null) return null;
            var d = merged.getOwnerDocument();
            var out = d.createElementNS(W, "w:tblBorders");
            for (var c : sides.values()) out.appendChild(c.cloneNode(true));
            return out;
        }
    }
}
