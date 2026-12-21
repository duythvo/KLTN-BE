package fit.iuh.innovation.service.form.sdt;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.service.form.sdt.SdtInspector.Kind;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;

class SdtEngineTest {
    final TableClassifier classifier = new TableClassifier();
    final SdtInspector inspector = new SdtInspector();
    final TableFieldTransformer transformer = new TableFieldTransformer(classifier);

    static final String BORDERS =
            "<w:tblBorders><w:top w:val=\"single\" w:sz=\"4\"/><w:left w:val=\"single\" w:sz=\"4\"/>"
                    + "<w:bottom w:val=\"single\" w:sz=\"4\"/><w:right w:val=\"single\" w:sz=\"4\"/>"
                    + "<w:insideH w:val=\"single\" w:sz=\"4\"/><w:insideV w:val=\"single\" w:sz=\"4\"/></w:tblBorders>";

    // ------------------------------------------------------------ slug

    @Test
    void slugKeepsAtMostFourWordsWithoutAccents() {
        assertEquals("bien_nay_dai_qua", VariableKeys.slug("Biến này dài quá trời đấy"));
        assertEquals("ho_va_ten", VariableKeys.slug("Họ và tên:"));
        assertEquals("don_vi_cong_tac", VariableKeys.slug("Đơn vị công tác"));
        assertEquals("field_1_chinh_tri_tu", VariableKeys.slug("1. Chính trị tư tưởng"));
        assertEquals("ho_va_ten_2", VariableKeys.unique("ho_va_ten", List.of("ho_va_ten")));
    }

    // ------------------------------------------------------------ real administrative forms

    @Test
    void realFormSeparatesLayoutTablesFromBorderedListTable() throws Exception {
        var tables = classifier.analyze(fixture("mau01"));
        assertEquals(2, tables.size());
        assertFalse(tables.get(0).dataTable(), "quốc hiệu/tiêu ngữ là bảng layout");
        var list = tables.get(1);
        assertTrue(list.dataTable());
        assertEquals("style:TableGrid", list.borderSource());
        assertEquals(1, list.headerRows());
        assertEquals(1, list.templateRow());
        assertEquals(7, list.columns().size());
        assertEquals("ho_va_ten", list.columns().get(1).key());
    }

    @Test
    void signatureBlockWithExplicitNoneBordersIsNotADataTable() throws Exception {
        assertTrue(
                classifier.analyze(fixture("mau02")).stream()
                        .noneMatch(TableClassifier.TableAnalysis::dataTable));
    }

    // ------------------------------------------------------------ multi-row header

    static String twoLevelHeaderTable(boolean withTemplateRow) {
        String header =
                "<w:tr>"
                        + cell("STT", "<w:vMerge w:val=\"restart\"/>")
                        + cell("Thông tin cá nhân", "<w:gridSpan w:val=\"3\"/>")
                        + "</w:tr><w:tr>"
                        + cell("", "<w:vMerge/>")
                        + cell("Họ và tên", "")
                        + cell("Năm sinh", "")
                        + cell("Biến này dài quá trời đấy", "")
                        + "</w:tr>";
        String data =
                withTemplateRow
                        ? "<w:tr>"
                                + cell("", "")
                                + cell("", "")
                                + cell("", "")
                                + cell("", "")
                                + "</w:tr>"
                        : "";
        return "<w:tbl><w:tblPr>"
                + BORDERS
                + "</w:tblPr><w:tblGrid><w:gridCol/><w:gridCol/><w:gridCol/><w:gridCol/></w:tblGrid>"
                + header
                + data
                + "</w:tbl>";
    }

    @Test
    void twoLevelHeaderResolvesLeafColumnsAndMergedStt() throws Exception {
        var t = classifier.analyze(docx(twoLevelHeaderTable(true))).getFirst();
        assertTrue(t.dataTable());
        assertEquals(2, t.headerRows());
        assertEquals(2, t.templateRow());
        assertEquals(
                List.of("stt", "ho_va_ten", "nam_sinh", "bien_nay_dai_qua"),
                t.columns().stream().map(TableClassifier.Column::key).toList());
        assertEquals("STT", t.columns().getFirst().label());
    }

    @Test
    void scanningTableIsIdempotentAndCreatesColumnControls() throws Exception {
        byte[] once = transformer.apply(docx(twoLevelHeaderTable(true)), 0, null, null).docx();
        byte[] twice = transformer.apply(once, 0, null, null).docx();
        for (byte[] bytes : List.of(once, twice)) {
            var controls = inspector.inspect(bytes);
            assertEquals(1, controls.stream().filter(c -> c.kind() == Kind.TABLE).count());
            assertEquals(
                    List.of("stt", "ho_va_ten", "nam_sinh", "bien_nay_dai_qua"),
                    controls.stream()
                            .filter(c -> c.kind() == Kind.COLUMN)
                            .map(SdtInspector.SdtInfo::column)
                            .toList());
            assertTrue(
                    inspector.problems(controls).isEmpty(),
                    inspector.problems(controls).toString());
            var t = classifier.analyze(bytes).getFirst();
            assertTrue(t.scanned());
            assertEquals("bang_1", t.tableKey());
            assertEquals(3, t.rowCount());
        }
        assertTrue(
                new String(DocxXml.open(twice).write(), StandardCharsets.ISO_8859_1).length() > 0);
    }

    @Test
    void scanningHeaderOnlyTableAddsAPrototypeRow() throws Exception {
        var result = transformer.apply(docx(twoLevelHeaderTable(false)), 0, "danh_sach", null);
        assertEquals(3, result.table().rowCount());
        assertEquals("danh_sach", result.table().tableKey());
        assertEquals(
                4,
                inspector.inspect(result.docx()).stream()
                        .filter(c -> c.kind() == Kind.COLUMN)
                        .count());
    }

    @Test
    void userRenamedColumnsAreApplied() throws Exception {
        var specs =
                List.of(
                        new TableFieldTransformer.ColumnSpec(1, "ho_ten", "Họ tên"),
                        new TableFieldTransformer.ColumnSpec(2, "nam_sinh", "Năm sinh"));
        var controls =
                inspector.inspect(
                        transformer.apply(docx(twoLevelHeaderTable(true)), 0, null, specs).docx());
        assertEquals(
                List.of("ho_ten", "nam_sinh"),
                controls.stream()
                        .filter(c -> c.kind() == Kind.COLUMN)
                        .map(SdtInspector.SdtInfo::column)
                        .toList());
    }

    // ------------------------------------------------------------ border sources

    @Test
    void tableWithoutOuterBorderIsRejectedForScanning() throws Exception {
        String tbl =
                "<w:tbl><w:tblPr/><w:tblGrid><w:gridCol/></w:tblGrid><w:tr>"
                        + cell("A", "")
                        + "</w:tr><w:tr>"
                        + cell("", "")
                        + "</w:tr></w:tbl>";
        byte[] bytes = docx(tbl);
        assertFalse(classifier.analyze(bytes).getFirst().dataTable());
        assertThrows(
                MarkerTemplateValidationException.class,
                () -> transformer.apply(bytes, 0, null, null));
    }

    @Test
    void edgeCellBordersCountAsOuterBorder() throws Exception {
        String b =
                "<w:tcBorders><w:top w:val=\"single\"/><w:left w:val=\"single\"/><w:bottom w:val=\"single\"/><w:right w:val=\"single\"/></w:tcBorders>";
        String tbl =
                "<w:tbl><w:tblPr/><w:tblGrid><w:gridCol/></w:tblGrid><w:tr>"
                        + cell("Tên", b)
                        + "</w:tr><w:tr>"
                        + cell("", b)
                        + "</w:tr></w:tbl>";
        var t = classifier.analyze(docx(tbl)).getFirst();
        assertTrue(t.dataTable());
        assertEquals("cells", t.borderSource());
    }

    @Test
    void nestedTablesAreNotCountedAsBodyTables() throws Exception {
        String inner =
                "<w:tbl><w:tblPr>"
                        + BORDERS
                        + "</w:tblPr><w:tr>"
                        + cell("x", "")
                        + "</w:tr></w:tbl>";
        String outer = "<w:tbl><w:tblPr/><w:tr><w:tc>" + inner + "<w:p/></w:tc></w:tr></w:tbl>";
        assertEquals(1, classifier.analyze(docx(outer)).size());
    }

    @Test
    void inspectorAllowsRepeatedScalarButFlagsColumnOutsideTable() throws Exception {
        String sdt =
                "<w:sdt><w:sdtPr><w:tag w:val=\"kltn:ho_va_ten\"/><w:text/></w:sdtPr><w:sdtContent><w:r><w:t>[ho_va_ten]</w:t></w:r></w:sdtContent></w:sdt>";
        var controls = inspector.inspect(docx("<w:p>" + sdt + "</w:p><w:p>" + sdt + "</w:p>"));
        assertEquals(2, controls.size());
        assertEquals("text", controls.getFirst().controlType());
        assertEquals("inline", controls.getFirst().scope());
        assertTrue(inspector.problems(controls).isEmpty());
        String stray = sdt.replace("kltn:ho_va_ten", "kltn:bang_1.ho_ten");
        assertFalse(
                inspector.problems(inspector.inspect(docx("<w:p>" + stray + "</w:p>"))).isEmpty());
    }

    // ------------------------------------------------------------ helpers

    static String cell(String text, String tcPr) {
        String run =
                text.isEmpty() ? "" : "<w:r><w:rPr><w:b/></w:rPr><w:t>" + text + "</w:t></w:r>";
        return "<w:tc><w:tcPr>" + tcPr + "</w:tcPr><w:p>" + run + "</w:p></w:tc>";
    }

    static byte[] fixture(String name) throws Exception {
        try (var in =
                SdtEngineTest.class.getResourceAsStream(
                        "/docx-marker/" + name + "/original.docx")) {
            assertNotNull(in, name);
            return in.readAllBytes();
        }
    }

    static byte[] docx(String bodyXml) throws Exception {
        String document =
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                        + "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>"
                        + bodyXml
                        + "<w:p/></w:body></w:document>";
        String types =
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">"
                        + "<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>"
                        + "<Default Extension=\"xml\" ContentType=\"application/xml\"/>"
                        + "<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/></Types>";
        String rels =
                "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">"
                        + "<Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"word/document.xml\"/></Relationships>";
        try (var out = new ByteArrayOutputStream();
                var zip = new ZipOutputStream(out)) {
            for (var e :
                    List.of(
                            new String[] {"[Content_Types].xml", types},
                            new String[] {"_rels/.rels", rels},
                            new String[] {"word/document.xml", document})) {
                zip.putNextEntry(new ZipEntry(e[0]));
                zip.write(e[1].getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
            zip.finish();
            return out.toByteArray();
        }
    }
}
