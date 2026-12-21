package fit.iuh.innovation.service.form.sdt;

import static fit.iuh.innovation.service.form.sdt.DocxXml.*;
import static fit.iuh.innovation.service.form.sdt.SdtEngineTest.*;
import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.service.form.impl.SdtFillServiceImpl;
import fit.iuh.innovation.service.form.marker.*;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import java.util.*;
import org.junit.jupiter.api.Test;

class ComplexTableScanTest {
    final TableClassifier classifier = new TableClassifier();
    final TableFieldTransformer transformer = new TableFieldTransformer(classifier);

    static String scoredTable(int records) {
        String merge = "<w:vMerge w:val=\"restart\"/>";
        String head =
                "<w:tr>"
                        + cell("TT", merge)
                        + cell("Tác giả", merge)
                        + cell("Tên sáng kiến", merge)
                        + cell("Đề nghị", "<w:gridSpan w:val=\"2\"/>")
                        + cell("Thẩm định", "<w:gridSpan w:val=\"2\"/>")
                        + cell("Hạng mục", merge)
                        + cell("Điểm", merge)
                        + "</w:tr>"
                        + "<w:tr>"
                        + cell("", "<w:vMerge/>")
                        + cell("", "<w:vMerge/>")
                        + cell("", "<w:vMerge/>")
                        + cell("Hiệu quả", "")
                        + cell("Nhân rộng", "")
                        + cell("Căn cứ", "")
                        + cell("Ghi chú", "")
                        + cell("", "<w:vMerge/>")
                        + cell("", "<w:vMerge/>")
                        + "</w:tr>";
        StringBuilder body = new StringBuilder();
        for (int record = 0; record < records; record++)
            for (int row = 0; row < 5; row++) {
                body.append("<w:tr>");
                for (int col = 0; col < 7; col++)
                    body.append(
                            cell(
                                    row == 0 && col == 5 ? "Căn cứ cố định" : "",
                                    row == 0 ? merge : "<w:vMerge/>"));
                body.append(
                        cell(
                                new String[] {
                                            "Tính mới",
                                            "Tính khả thi",
                                            "Tính hiệu quả",
                                            "Tổng điểm",
                                            ""
                                        }
                                        [row],
                                ""));
                body.append(cell("", ""));
                body.append("</w:tr>");
            }
        return "<w:tbl><w:tblPr>"
                + BORDERS
                + "</w:tblPr><w:tblGrid>"
                + "<w:gridCol/>".repeat(9)
                + "</w:tblGrid>"
                + head
                + body
                + "</w:tbl>";
    }

    List<TableFieldTransformer.ColumnSpec> specs(TableClassifier.TableAnalysis table) {
        return table.columns().stream()
                .map(
                        c ->
                                new TableFieldTransformer.ColumnSpec(
                                        c.gridStart(), c.key(), c.label(), c.rowOffset()))
                .toList();
    }

    @Test
    void recognizesOneRecordWithTwoHeaderRowsAndKeepsFixedCriterionLabels() throws Exception {
        var table = classifier.analyze(docx(scoredTable(2))).getFirst();
        assertEquals(2, table.headerRows());
        assertEquals(2, table.templateRow());
        assertEquals(5, table.templateRowCount());
        assertEquals(4, table.columns().stream().filter(c -> c.gridStart() == 8).count());
        assertEquals(
                List.of(0, 1, 2, 3),
                table.columns().stream()
                        .filter(c -> c.gridStart() == 8)
                        .map(TableClassifier.Column::rowOffset)
                        .toList());
        assertTrue(
                table.columns().stream().noneMatch(c -> c.gridStart() == 7 || c.gridStart() == 5));
        assertEquals(
                5,
                table.cells().stream()
                        .filter(c -> c.row() == 2 && c.gridStart() == 1)
                        .findFirst()
                        .orElseThrow()
                        .rowSpan());
        assertTrue(
                table.columns().stream()
                        .filter(c -> c.gridStart() == 8)
                        .findFirst()
                        .orElseThrow()
                        .label()
                        .contains("Tính mới"));
    }

    @Test
    void defaultScanAndRescanExportTenCompleteGroupsWithoutChangingStaticCells() throws Exception {
        byte[] source = docx(scoredTable(1));
        var proposal = classifier.analyze(source).getFirst();
        byte[] scanned = transformer.apply(source, 0, "ideas", null).docx();
        var again = classifier.analyze(scanned).getFirst();
        assertEquals(5, again.templateRowCount());
        assertEquals(2, again.templateRow());
        assertEquals(
                proposal.columns().stream().map(TableClassifier.Column::key).toList(),
                again.columns().stream().map(TableClassifier.Column::key).toList());
        byte[] rescanned = transformer.apply(scanned, 0, null, null).docx();
        var columns =
                again.columns().stream()
                        .map(
                                c ->
                                        new MarkerFieldSchema(
                                                c.key(), c.label(), "text", null, null, null, null,
                                                null, null, null, 1.0))
                        .toList();
        var field =
                new MarkerFieldSchema(
                        "ideas", "Ideas", "table", null, null, null, columns, null, null, null,
                        1.0);
        var input = new ArrayList<Map<String, Object>>();
        for (int n = 0; n < 10; n++) {
            Map<String, Object> row = new LinkedHashMap<>();
            for (var c : again.columns())
                row.put(
                        c.key(),
                        c.gridStart() == 1
                                ? "Author " + n + "\nCoauthor " + n
                                : c.gridStart() == 2
                                        ? "Idea " + n
                                        : "Value " + n + " " + c.rowOffset());
            input.add(row);
        }
        var inspector = new SdtInspector();
        var fill =
                new SdtFillServiceImpl(
                        new SdtTemplateValidator(new MarkerTemplateValidator(), inspector),
                        new MarkerValueValidator(),
                        inspector);
        byte[] output = fill.fill(rescanned, List.of(field), Map.of("ideas", input), true, true);
        assertEquals(TableRescanTest.headerRows(source, 2), TableRescanTest.headerRows(output, 2));
        var xml = DocxXml.open(output).doc(DOCUMENT);
        assertEquals(52, TableClassifier.rows(TableClassifier.bodyTables(xml).getFirst()).size());
        String content = xml.getDocumentElement().getTextContent();
        for (String label :
                List.of("Tính mới", "Tính khả thi", "Tính hiệu quả", "Tổng điểm", "Căn cứ cố định"))
            assertEquals(10, content.split(label, -1).length - 1);
        assertTrue(content.contains("Idea 9"));
        assertTrue(content.contains("Coauthor 9"));
        assertEquals(
                DocxXml.open(source).doc(DOCUMENT).getElementsByTagNameNS(W, "vMerge").getLength()
                        - 35
                        + 350,
                xml.getElementsByTagNameNS(W, "vMerge").getLength());
    }

    @Test
    void rejectsPartialMergesNestedTablesDuplicateCellsAndEmptySelection() throws Exception {
        byte[] source = docx(scoredTable(1));
        var table = classifier.analyze(source).getFirst();
        var columns = specs(table);
        assertThrows(
                MarkerTemplateValidationException.class,
                () -> transformer.apply(source, 0, "ideas", columns, 4, 2));
        assertThrows(
                MarkerTemplateValidationException.class,
                () -> transformer.apply(source, 0, "ideas", columns, 4, 3));
        assertThrows(
                MarkerTemplateValidationException.class,
                () -> transformer.apply(source, 0, "ideas", List.of(), 5, 2));
        assertThrows(
                MarkerTemplateValidationException.class,
                () ->
                        transformer.apply(
                                source,
                                0,
                                "ideas",
                                List.of(
                                        columns.getFirst(),
                                        new TableFieldTransformer.ColumnSpec(
                                                columns.getFirst().gridStart(),
                                                "other",
                                                "Other",
                                                0)),
                                5,
                                2));
        assertThrows(
                MarkerTemplateValidationException.class,
                () ->
                        transformer.apply(
                                source,
                                0,
                                "ideas",
                                List.of(
                                        new TableFieldTransformer.ColumnSpec(
                                                0, "invalid", "Invalid", 1)),
                                5,
                                2));
        byte[] nested =
                docx(
                        scoredTable(1)
                                .replace(
                                        "Căn cứ cố định</w:t></w:r></w:p>",
                                        "Căn cứ cố định</w:t></w:r></w:p><w:tbl><w:tr>"
                                                + cell("Nested", "")
                                                + "</w:tr></w:tbl>"));
        assertThrows(
                MarkerTemplateValidationException.class,
                () -> transformer.apply(nested, 0, "ideas", columns, 5, 2));
    }

    @Test
    void explicitStartKeepsRowsOutsideTheSelectedRecord() throws Exception {
        byte[] source = docx(scoredTable(2));
        var table = classifier.analyze(source).getFirst();
        var scanned = transformer.apply(source, 0, "ideas", specs(table), 5, 7);
        assertEquals(7, scanned.table().templateRow());
        assertEquals(5, scanned.table().templateRowCount());
        assertThrows(
                MarkerTemplateValidationException.class,
                () -> transformer.apply(scanned.docx(), 0, null, null, 4, 7));
    }

    @Test
    void movingAVariableToAnotherCellRemovesItsOldBinding() throws Exception {
        byte[] scanned = transformer.apply(docx(scoredTable(1)), 0, "ideas", null).docx();
        var table = classifier.analyze(scanned).getFirst();
        var columns = new ArrayList<>(specs(table));
        var moved = columns.removeFirst();
        columns.add(new TableFieldTransformer.ColumnSpec(7, moved.key(), "Moved", 0));
        byte[] updated = transformer.apply(scanned, 0, null, columns, 5, 2).docx();
        assertEquals(
                1,
                new SdtInspector()
                        .inspect(updated).stream()
                                .filter(c -> ("kltn:ideas." + moved.key()).equals(c.tag()))
                                .count());
        var row =
                TableClassifier.rows(
                                TableClassifier.bodyTables(DocxXml.open(updated).doc(DOCUMENT))
                                        .getFirst())
                        .get(2);
        assertEquals(0, row.cells().getFirst().tc().getElementsByTagNameNS(W, "sdt").getLength());
    }
}
