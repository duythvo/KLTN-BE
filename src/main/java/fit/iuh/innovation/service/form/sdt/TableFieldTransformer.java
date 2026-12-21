package fit.iuh.innovation.service.form.sdt;

import static fit.iuh.innovation.service.form.sdt.DocxXml.*;

import fit.iuh.innovation.service.form.sdt.TableClassifier.Row;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;

/**
 * "Quét bảng": biến dòng mẫu của bảng dữ liệu thành dòng lặp, mỗi cột lá một content control.
 * Idempotent: quét lại một bảng sẽ ghi lại dòng mẫu thay vì nhân đôi nó.
 */
@Component
@RequiredArgsConstructor
public class TableFieldTransformer {
    private final TableClassifier classifier;

    /** Một cột người dùng chọn / đổi tên. {@code gridStart} xác định ô tiêu đề lá. */
    public record ColumnSpec(int gridStart, String key, String label, Integer rowOffset) {
        public ColumnSpec(int gridStart, String key, String label) {
            this(gridStart, key, label, 0);
        }
    }

    /** DOCX sau khi quét bảng và kết quả phân tích lại bảng đó. */
    public record Result(byte[] docx, TableClassifier.TableAnalysis table) {}

    /** Quét bảng thứ {@code tableIndex} với các cột được chọn. */
    public Result apply(
            byte[] docx, int tableIndex, String requestedKey, List<ColumnSpec> requested) {
        return apply(docx, tableIndex, requestedKey, requested, null);
    }

    /** Như trên, chỉ định số dòng mẫu ({@code requestedRowCount}). */
    public Result apply(
            byte[] docx,
            int tableIndex,
            String requestedKey,
            List<ColumnSpec> requested,
            Integer requestedRowCount) {
        return apply(docx, tableIndex, requestedKey, requested, requestedRowCount, null);
    }

    /** Như trên, chỉ định thêm dòng bắt đầu của dòng mẫu ({@code requestedStart}). */
    public Result apply(
            byte[] docx,
            int tableIndex,
            String requestedKey,
            List<ColumnSpec> requested,
            Integer requestedRowCount,
            Integer requestedStart) {
        var pkg = DocxXml.open(docx);
        Document doc = pkg.doc(DOCUMENT);
        var tables = TableClassifier.bodyTables(doc);
        if (tableIndex < 0 || tableIndex >= tables.size())
            throw fail("Không tìm thấy bảng số " + (tableIndex + 1));
        Element tbl = tables.get(tableIndex);
        var analysis = classifier.analyze(pkg).get(tableIndex);
        if (!analysis.dataTable())
            throw fail(
                    "Bảng "
                            + (tableIndex + 1)
                            + " không có viền ngoài đầy đủ nên không phải bảng dữ liệu.");

        String tableKey =
                analysis.scanned()
                        ? analysis.tableKey()
                        : (requestedKey == null || requestedKey.isBlank()
                                ? analysis.tableKey()
                                : requestedKey);
        if (!VariableKeys.isValidKey(tableKey)) throw fail("Tên bảng không hợp lệ: " + tableKey);

        List<ColumnSpec> columns =
                requested == null
                        ? analysis.columns().stream()
                                .map(
                                        c ->
                                                new ColumnSpec(
                                                        c.gridStart(),
                                                        c.key(),
                                                        c.label(),
                                                        c.rowOffset()))
                                .toList()
                        : requested;
        if (columns.isEmpty()) throw fail("Cần chọn ít nhất một ô tạo biến.");
        Set<String> keys = new HashSet<>();
        for (var c : columns) {
            if (c == null || c.key() == null || c.gridStart() < 0)
                throw fail("Vị trí hoặc mã biến không hợp lệ.");
            if (!VariableKeys.isValidKey(c.key())) throw fail("Tên cột không hợp lệ: " + c.key());
            if (!keys.add(c.key())) throw fail("Tên cột bị trùng: " + c.key());
        }

        preserveColumnLayout(tbl);
        var rows = TableClassifier.rows(tbl);
        Element prototype;
        if (requestedStart != null && (requestedStart < 0 || requestedStart > rows.size()))
            throw fail("Hàng bắt đầu cụm không hợp lệ.");
        if (analysis.templateRow() == null
                && (requestedStart == null || requestedStart == rows.size())) {
            prototype = blankRowFrom(rows.get(analysis.headerRows() - 1).tr());
            insertAfter(rows.get(analysis.headerRows() - 1).tr(), prototype);
        } else {
            int start = requestedStart == null ? analysis.templateRow() : requestedStart;
            if (start >= rows.size()) throw fail("Hàng bắt đầu cụm nằm ngoài bảng.");
            prototype = rows.get(start).tr();
        }
        int rowCount = requestedRowCount == null ? analysis.templateRowCount() : requestedRowCount;
        if (rowCount < 1 || rowCount > 100) throw fail("Cụm mẫu cần từ 1 đến 100 dòng.");
        var currentRows = TableClassifier.rows(tbl);
        int first = 0;
        while (first < currentRows.size() && !currentRows.get(first).tr().isSameNode(prototype))
            first++;
        if (first + rowCount > currentRows.size()) throw fail("Cụm dòng mẫu vượt quá bảng.");
        var prototypes = new ArrayList<Element>();
        for (int n = 0; n < rowCount; n++) prototypes.add(currentRows.get(first + n).tr());
        for (var row : prototypes) {
            if (row.getElementsByTagNameNS(W, "tbl").getLength() > 0)
                throw fail("Chưa hỗ trợ cụm có bảng lồng trong ô.");
            var placed =
                    currentRows.stream()
                            .filter(r -> r.tr().isSameNode(row))
                            .findFirst()
                            .orElseThrow();
            for (var cell : placed.cells())
                if (cell.vContinue() && (cell.origin() == null || cell.origin().row() < first))
                    throw fail("Hàng bắt đầu cắt ngang ô gộp dọc. Hãy chọn từ ô đầu của vùng gộp.");
        }
        if (analysis.scanned()) {
            var existing =
                    currentRows.stream().filter(r -> r.tableTag() != null).map(Row::tr).toList();
            if (existing.stream()
                    .anyMatch(r -> prototypes.stream().noneMatch(p -> p.isSameNode(r))))
                throw fail(
                        "Cụm mới cần chứa toàn bộ cụm đã quét; dùng lại Word gốc nếu muốn thu nhỏ cụm.");
        }
        if (first + rowCount < currentRows.size())
            for (var cell : currentRows.get(first + rowCount).cells())
                if (cell.vContinue()
                        && cell.origin() != null
                        && cell.origin().row() >= first
                        && cell.origin().row() < first + rowCount)
                    throw fail("Cần chọn đủ cụm dòng để giữ ô gộp dọc.");
        for (int n = 0; n < prototypes.size(); n++) {
            var row = unwrapRow(prototypes.get(n));
            stripRowHeaderFlag(row);
            prototypes.set(n, row);
        }
        var placedRows = TableClassifier.rows(tbl);
        Set<Element> targets = Collections.newSetFromMap(new IdentityHashMap<>());
        for (var spec : columns) {
            int offset = spec.rowOffset() == null ? 0 : spec.rowOffset();
            if (offset < 0 || offset >= rowCount)
                throw fail("Dòng của biến nằm ngoài cụm mẫu: " + spec.key());
            var proto = prototypes.get(offset);
            var row =
                    placedRows.stream()
                            .filter(r -> r.tr().isSameNode(proto))
                            .findFirst()
                            .orElseThrow();
            var cell =
                    row.cells().stream()
                            .filter(c -> c.gridStart() == spec.gridStart())
                            .findFirst()
                            .orElseThrow(() -> fail("Dòng mẫu không có ô cho biến " + spec.key()));
            if (cell.vContinue()) throw fail("Đặt biến ở ô đầu của vùng gộp dọc: " + spec.key());
            if (!targets.add(cell.tc()))
                throw fail("Một ô chỉ có một biến cột; chọn dòng khác cho " + spec.key());
            fillCell(
                    doc,
                    cell.tc(),
                    "kltn:" + tableKey + "." + spec.key(),
                    spec.label(),
                    "[" + spec.key() + "]");
        }
        for (var row : prototypes) {
            var nodes = row.getElementsByTagNameNS(W, "sdt");
            List<Element> stale = new ArrayList<>();
            for (int n = 0; n < nodes.getLength(); n++) {
                var control = (Element) nodes.item(n);
                String tag = TableClassifier.sdtTag(control);
                Node owner = control;
                while (owner instanceof Element e && !is(e, "tc")) owner = owner.getParentNode();
                if (tag != null
                        && tag.startsWith("kltn:" + tableKey + ".")
                        && !targets.contains(owner)) stale.add(control);
            }
            for (var control : stale) {
                var content = child(control, "sdtContent");
                var parent = control.getParentNode();
                if (content != null)
                    while (content.hasChildNodes())
                        parent.insertBefore(content.getFirstChild(), control);
                parent.removeChild(control);
            }
        }
        var wrapper =
                SdtBuilder.rowWrapper(
                        doc, VariableKeys.TABLE_TAG_PREFIX + tableKey, "Bảng " + (tableIndex + 1));
        prototypes.getFirst().getParentNode().insertBefore(wrapper, prototypes.getFirst());
        for (var row : prototypes) child(wrapper, "sdtContent").appendChild(row);

        pkg.markChanged(DOCUMENT);
        byte[] out = pkg.write();
        return new Result(out, classifier.analyze(out).get(tableIndex));
    }

    /** A fixed cell (bảng chấm điểm: one row = one criterion) that becomes a plain variable. */
    public record CellSpec(int row, int gridStart, String key, String label) {}

    /**
     * Bảng cố định (không lặp dòng): mỗi ô được chọn thành một biến đơn "kltn:key", các ô khác giữ
     * nguyên. Dùng cho phiếu chấm, nơi mỗi dòng tiêu chí có ô điểm riêng.
     */
    public Result applyCells(byte[] docx, int tableIndex, List<CellSpec> cells) {
        var pkg = DocxXml.open(docx);
        Document doc = pkg.doc(DOCUMENT);
        var tables = TableClassifier.bodyTables(doc);
        if (tableIndex < 0 || tableIndex >= tables.size())
            throw fail("Không tìm thấy bảng số " + (tableIndex + 1));
        if (cells == null || cells.isEmpty() || cells.size() > 500)
            throw fail("Chọn từ 1 đến 500 ô tạo biến.");
        Element tbl = tables.get(tableIndex);
        if (tbl.getElementsByTagNameNS(W, "tbl").getLength() > 0)
            throw fail("Chưa hỗ trợ bảng có bảng lồng trong ô.");
        preserveColumnLayout(tbl);
        var rows = TableClassifier.rows(tbl);
        Set<String> keys = new HashSet<>();
        Set<Element> targets = Collections.newSetFromMap(new IdentityHashMap<>());
        for (var spec : cells) {
            if (spec == null || spec.key() == null || !VariableKeys.isValidKey(spec.key()))
                throw fail("Mã biến không hợp lệ: " + (spec == null ? null : spec.key()));
            if (!keys.add(spec.key())) throw fail("Mã biến bị trùng: " + spec.key());
            if (spec.row() < 0 || spec.row() >= rows.size())
                throw fail("Dòng không có trong bảng: " + spec.key());
            var cell =
                    rows.get(spec.row()).cells().stream()
                            .filter(c -> c.gridStart() == spec.gridStart())
                            .findFirst()
                            .orElseThrow(() -> fail("Không có ô cho biến " + spec.key()));
            if (cell.vContinue()) throw fail("Đặt biến ở ô đầu của vùng gộp dọc: " + spec.key());
            if (!targets.add(cell.tc())) throw fail("Một ô chỉ có một biến: " + spec.key());
            if (cell.tc().getElementsByTagNameNS(W, "sdt").getLength() > 0)
                throw fail("Ô đã có biến: " + spec.key());
            fillCell(
                    doc,
                    cell.tc(),
                    "kltn:" + spec.key(),
                    spec.label() == null ? spec.key() : spec.label(),
                    "[" + spec.key() + "]");
        }
        pkg.markChanged(DOCUMENT);
        byte[] out = pkg.write();
        return new Result(out, classifier.analyze(out).get(tableIndex));
    }

    /** Khóa biến dài không được làm AutoFit chia lại độ rộng cột của tiêu đề. */
    private static void preserveColumnLayout(Element tbl) {
        var grid = child(tbl, "tblGrid");
        if (grid == null) return;
        var columns = children(grid, "gridCol");
        if (columns.isEmpty()) return;
        for (var column : columns) {
            try {
                if (Long.parseLong(column.getAttributeNS(W, "w")) <= 0) return;
            } catch (NumberFormatException ex) {
                // không có độ rộng tin cậy: giữ quy tắc co giãn của Word thay vì tự đặt lưới
                return;
            }
        }
        var properties = child(tbl, "tblPr");
        if (properties == null) {
            properties = el(tbl.getOwnerDocument(), "tblPr");
            tbl.insertBefore(properties, tbl.getFirstChild());
        }
        var layout = child(properties, "tblLayout");
        if (layout == null) {
            layout = el(tbl.getOwnerDocument(), "tblLayout");
            // CT_TblPr đặt layout trước lề ô, look, caption và thuộc tính revision.
            Node before = null;
            for (var property : children(properties)) {
                if (Set.of("tblCellMar", "tblLook", "tblCaption", "tblDescription", "tblPrChange")
                        .contains(property.getLocalName())) {
                    before = property;
                    break;
                }
            }
            properties.insertBefore(layout, before);
        }
        layout.setAttributeNS(W, "w:type", "fixed");
    }

    private static void fillCell(
            Document d, Element tc, String tag, String alias, String placeholder) {
        Element firstParagraph = null;
        Element runProps = null;
        for (var c : children(tc)) {
            if (is(c, "p") && firstParagraph == null) firstParagraph = c;
        }
        if (firstParagraph != null) runProps = firstRunProperties(firstParagraph);
        // bỏ mọi khối trừ tcPr; giữ một đoạn văn (kèm pPr) để chứa biến
        Element pPr = firstParagraph == null ? null : child(firstParagraph, "pPr");
        for (var c : children(tc)) if (!is(c, "tcPr")) tc.removeChild(c);
        var p = el(d, "p");
        if (pPr != null) p.appendChild(pPr.cloneNode(true));
        p.appendChild(SdtBuilder.inlineText(d, tag, alias, placeholder, runProps));
        tc.appendChild(p);
    }

    /** rPr của text run đầu tiên, không có thì lấy thuộc tính run của dấu đoạn. */
    private static Element firstRunProperties(Element p) {
        var runs = p.getElementsByTagNameNS(W, "r");
        for (int i = 0; i < runs.getLength(); i++) {
            var rPr = child((Element) runs.item(i), "rPr");
            if (rPr != null) return withoutRevisionMarks(rPr);
        }
        var mark = child(child(p, "pPr"), "rPr");
        return mark == null ? null : withoutRevisionMarks(mark);
    }

    private static Element withoutRevisionMarks(Element rPr) {
        var copy = (Element) rPr.cloneNode(true);
        for (var c : children(copy))
            if (is(c, "ins") || is(c, "del") || is(c, "rPrChange")) copy.removeChild(c);
        return copy;
    }

    private static Element blankRowFrom(Element headerRow) {
        var row = (Element) headerRow.cloneNode(true);
        for (var tc : TableClassifier.cellsOf(row)) {
            Element pPr = null;
            for (var c : children(tc)) {
                if (is(c, "p") && pPr == null) pPr = child(c, "pPr");
            }
            var keepPPr = pPr == null ? null : (Element) pPr.cloneNode(true);
            for (var c : children(tc)) if (!is(c, "tcPr")) tc.removeChild(c);
            var p = el(tc.getOwnerDocument(), "p");
            if (keepPPr != null) p.appendChild(keepPPr);
            tc.appendChild(p);
        }
        removeVerticalMerges(row);
        return row;
    }

    /** Nếu dòng đã nằm trong content control kltn:table thì đưa ra ngoài và bỏ lớp bọc. */
    private static Element unwrapRow(Element tr) {
        Node content = tr.getParentNode();
        if (content instanceof Element c
                && is(c, "sdtContent")
                && c.getParentNode() instanceof Element sdt
                && is(sdt, "sdt")) {
            String tag = TableClassifier.sdtTag(sdt);
            if (tag != null && tag.startsWith(VariableKeys.TABLE_TAG_PREFIX)) {
                var parent = sdt.getParentNode();
                for (var row : new ArrayList<>(children(c, "tr"))) parent.insertBefore(row, sdt);
                parent.removeChild(sdt);
            }
        }
        return tr;
    }

    private static void stripRowHeaderFlag(Element tr) {
        var trPr = child(tr, "trPr");
        var h = child(trPr, "tblHeader");
        if (h != null) trPr.removeChild(h);
    }

    private static void removeVerticalMerges(Element tr) {
        for (var tc : TableClassifier.cellsOf(tr)) {
            var tcPr = child(tc, "tcPr");
            var v = child(tcPr, "vMerge");
            if (v != null) tcPr.removeChild(v);
        }
    }

    private static void insertAfter(Element ref, Element node) {
        var next = ref.getNextSibling();
        if (next == null) ref.getParentNode().appendChild(node);
        else ref.getParentNode().insertBefore(node, next);
    }
}
