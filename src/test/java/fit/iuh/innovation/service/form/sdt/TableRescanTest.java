package fit.iuh.innovation.service.form.sdt;

import static fit.iuh.innovation.service.form.sdt.DocxXml.*;
import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.service.form.impl.SdtFillServiceImpl;
import java.io.StringWriter;
import java.util.List;
import javax.xml.transform.TransformerFactory;
import javax.xml.transform.dom.DOMSource;
import javax.xml.transform.stream.StreamResult;
import org.junit.jupiter.api.Test;

/**
 * "Quét lại bảng": the header stays as it was and columns keep the keys (and so the settings)
 * chosen before.
 */
class TableRescanTest {
    final TableClassifier classifier = new TableClassifier();
    final TableFieldTransformer transformer = new TableFieldTransformer(classifier);

    static String headerRows(byte[] docx, int headerRows) throws Exception {
        var tbl = TableClassifier.bodyTables(DocxXml.open(docx).doc(DocxXml.DOCUMENT)).getFirst();
        var out = new StringWriter();
        var rows = TableClassifier.rows(tbl);
        var t = TransformerFactory.newInstance().newTransformer();
        for (int i = 0; i < headerRows; i++)
            t.transform(new DOMSource(rows.get(i).tr()), new StreamResult(out));
        return out.toString();
    }

    @Test
    void rescanKeepsRenamedColumnKeysAndTheHeader() throws Exception {
        byte[] source = SdtEngineTest.docx(SdtEngineTest.twoLevelHeaderTable(true));
        var first = classifier.analyze(source).getFirst();
        assertFalse(first.scanned());
        // the author renames the first column key (stt -> so_thu_tu) when scanning
        List<TableFieldTransformer.ColumnSpec> specs =
                first.columns().stream()
                        .map(
                                c ->
                                        new TableFieldTransformer.ColumnSpec(
                                                c.gridStart(),
                                                c.gridStart() == 0 ? "so_thu_tu" : c.key(),
                                                c.label()))
                        .toList();
        byte[] scanned = transformer.apply(source, 0, "thanh_vien", specs).docx();
        String headerBefore = headerRows(scanned, first.headerRows());

        var again = classifier.analyze(scanned).getFirst();
        assertTrue(again.scanned());
        assertEquals("thanh_vien", again.tableKey());
        assertEquals(
                specs.stream().map(TableFieldTransformer.ColumnSpec::key).toList(),
                again.columns().stream().map(TableClassifier.Column::key).toList(),
                "quét lại đề xuất đúng mã cột đang dùng");
        assertEquals("STT", again.columns().getFirst().label(), "nhãn lấy từ tiêu đề, không đổi");

        // re-scan with the proposal: same variables, header untouched, still one prototype row
        byte[] rescanned = transformer.apply(scanned, 0, null, null).docx();
        assertEquals(
                headerBefore, headerRows(rescanned, again.headerRows()), "hàng tiêu đề giữ nguyên");
        var controls = new SdtInspector().inspect(rescanned);
        assertEquals(1, controls.stream().filter(c -> c.kind() == SdtInspector.Kind.TABLE).count());
        assertTrue(controls.stream().anyMatch(c -> "kltn:thanh_vien.so_thu_tu".equals(c.tag())));
        assertFalse(controls.stream().anyMatch(c -> "kltn:thanh_vien.stt".equals(c.tag())));
    }

    @Test
    void longPlaceholdersFreezeUnequalColumnsWithoutChangingHeaderFormatting() throws Exception {
        int[] widths = {720, 900, 1150, 1640, 1050, 1260, 2890};
        String[] labels = {
            "Số TT",
            "Họ và tên",
            "Ngày tháng năm sinh",
            "Nơi công tác (hoặc nơi thường trú)",
            "Chức danh",
            "Trình độ chuyên môn",
            "Tỷ lệ (%) đóng góp vào việc tạo ra sáng kiến"
        };
        StringBuilder grid = new StringBuilder(),
                header = new StringBuilder(),
                data = new StringBuilder();
        for (int i = 0; i < widths.length; i++) {
            grid.append("<w:gridCol w:w=\"").append(widths[i]).append("\"/>");
            String tcPr =
                    "<w:tcPr><w:tcW w:type=\"dxa\" w:w=\""
                            + widths[i]
                            + "\"/><w:vAlign w:val=\"center\"/></w:tcPr>";
            header.append("<w:tc>")
                    .append(tcPr)
                    .append(
                            "<w:p><w:pPr><w:jc w:val=\"center\"/><w:spacing w:after=\"0\"/></w:pPr>")
                    .append(
                            "<w:r><w:rPr><w:b/><w:rFonts w:ascii=\"Times New Roman\"/><w:sz w:val=\"26\"/></w:rPr><w:t>")
                    .append(labels[i])
                    .append("</w:t></w:r></w:p></w:tc>");
            data.append("<w:tc>").append(tcPr).append("<w:p/></w:tc>");
        }
        byte[] source =
                SdtEngineTest.docx(
                        "<w:tbl><w:tblPr><w:tblW w:type=\"pct\" w:w=\"5000\"/>"
                                + SdtEngineTest.BORDERS
                                + "<w:tblLayout w:type=\"autofit\"/><w:tblLook w:val=\"04A0\"/></w:tblPr><w:tblGrid>"
                                + grid
                                + "</w:tblGrid><w:tr><w:trPr><w:tblHeader/></w:trPr>"
                                + header
                                + "</w:tr><w:tr>"
                                + data
                                + "</w:tr></w:tbl>");
        String originalHeader = headerRows(source, 1);
        byte[] scanned = transformer.apply(source, 0, null, null).docx();
        for (byte[] output : List.of(scanned, transformer.apply(scanned, 0, null, null).docx())) {
            assertEquals(
                    originalHeader,
                    headerRows(output, 1),
                    "first scan and rescan must preserve all header XML");
            var table = TableClassifier.bodyTables(DocxXml.open(output).doc(DOCUMENT)).getFirst();
            var properties = child(table, "tblPr");
            assertEquals("fixed", child(properties, "tblLayout").getAttributeNS(W, "type"));
            assertEquals("pct", child(properties, "tblW").getAttributeNS(W, "type"));
            assertEquals("5000", child(properties, "tblW").getAttributeNS(W, "w"));
            var cols = children(child(table, "tblGrid"), "gridCol");
            var rows = TableClassifier.rows(table);
            for (int i = 0; i < widths.length; i++) {
                assertEquals(String.valueOf(widths[i]), cols.get(i).getAttributeNS(W, "w"));
                assertEquals(
                        String.valueOf(widths[i]),
                        child(child(rows.get(1).cells().get(i).tc(), "tcPr"), "tcW")
                                .getAttributeNS(W, "w"));
            }
        }
    }

    @Test
    void unknownGridWidthsAreNotReplacedWithInventedSizes() throws Exception {
        byte[] output =
                transformer
                        .apply(
                                SdtEngineTest.docx(SdtEngineTest.twoLevelHeaderTable(true)),
                                0,
                                null,
                                null)
                        .docx();
        var table = TableClassifier.bodyTables(DocxXml.open(output).doc(DOCUMENT)).getFirst();
        assertNull(child(child(table, "tblPr"), "tblLayout"));
    }

    @Test
    void multirowPrototypePreservesVerticalMergesAndStaticLabelsForTenInnovations()
            throws Exception {
        String table =
                "<w:tbl><w:tblPr>"
                        + SdtEngineTest.BORDERS
                        + "</w:tblPr><w:tblGrid><w:gridCol/><w:gridCol/><w:gridCol/></w:tblGrid>"
                        + "<w:tr><w:trPr><w:tblHeader/></w:trPr>"
                        + SdtEngineTest.cell("Name", "")
                        + SdtEngineTest.cell("Criterion", "")
                        + SdtEngineTest.cell("Score", "")
                        + "</w:tr>"
                        + "<w:tr>"
                        + SdtEngineTest.cell("", "<w:vMerge w:val=\"restart\"/>")
                        + SdtEngineTest.cell("Novelty", "")
                        + SdtEngineTest.cell("", "")
                        + "</w:tr>"
                        + "<w:tr>"
                        + SdtEngineTest.cell("", "<w:vMerge/>")
                        + SdtEngineTest.cell("Total", "")
                        + SdtEngineTest.cell("", "")
                        + "</w:tr></w:tbl>";
        byte[] source = SdtEngineTest.docx(table);
        var specs =
                List.of(
                        new TableFieldTransformer.ColumnSpec(0, "name", "Name", 0),
                        new TableFieldTransformer.ColumnSpec(2, "novelty", "Novelty", 0),
                        new TableFieldTransformer.ColumnSpec(2, "total", "Total", 1));
        byte[] scanned = transformer.apply(source, 0, "ideas", specs, 2).docx();
        byte[] rescanned = transformer.apply(scanned, 0, null, null).docx();
        assertEquals(2, classifier.analyze(rescanned).getFirst().templateRowCount());
        assertEquals(
                List.of(0, 0, 1),
                classifier.analyze(rescanned).getFirst().columns().stream()
                        .map(TableClassifier.Column::rowOffset)
                        .toList());
        var fields =
                new tools.jackson.databind.ObjectMapper()
                        .readValue(
                                "[{\"name\":\"ideas\",\"label\":\"Ideas\",\"type\":\"table\",\"confidence\":1,\"columns\":[{\"name\":\"name\",\"label\":\"Name\",\"type\":\"text\",\"confidence\":1},{\"name\":\"novelty\",\"label\":\"Novelty\",\"type\":\"number\",\"confidence\":1},{\"name\":\"total\",\"label\":\"Total\",\"type\":\"number\",\"confidence\":1}]}]",
                                fit.iuh.innovation.dto.request.form.MarkerFieldSchema[].class);
        var inspector = new SdtInspector();
        var fill =
                new SdtFillServiceImpl(
                        new SdtTemplateValidator(
                                new fit.iuh.innovation.service.form.marker
                                        .MarkerTemplateValidator(),
                                inspector),
                        new fit.iuh.innovation.service.form.marker.MarkerValueValidator(),
                        inspector);
        var rows = new java.util.ArrayList<java.util.Map<String, Object>>();
        for (int n = 0; n < 10; n++)
            rows.add(java.util.Map.of("name", "Idea " + n, "novelty", n, "total", 80 + n));
        byte[] output =
                fill.fill(rescanned, List.of(fields), java.util.Map.of("ideas", rows), true, true);
        assertEquals(headerRows(source, 1), headerRows(output, 1));
        var xml = DocxXml.open(output).doc(DOCUMENT);
        assertEquals(21, TableClassifier.rows(TableClassifier.bodyTables(xml).getFirst()).size());
        assertEquals(20, xml.getElementsByTagNameNS(W, "vMerge").getLength());
        String text = xml.getDocumentElement().getTextContent();
        assertEquals(10, text.split("Novelty", -1).length - 1);
        assertTrue(text.contains("Idea 9"));
        assertTrue(text.contains("89"));
    }
}
