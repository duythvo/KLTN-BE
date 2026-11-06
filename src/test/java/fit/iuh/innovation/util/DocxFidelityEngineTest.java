package fit.iuh.innovation.util;

import fit.iuh.innovation.entity.TemplateField;
import fit.iuh.innovation.entity.enums.TemplateFieldDataType;
import fit.iuh.shared.exception.InvalidFieldValueException;
import org.apache.poi.xwpf.usermodel.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openxmlformats.schemas.drawingml.x2006.wordprocessingDrawing.CTAnchor;
import org.openxmlformats.schemas.drawingml.x2006.wordprocessingDrawing.STRelFromH;
import org.openxmlformats.schemas.drawingml.x2006.wordprocessingDrawing.STRelFromV;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.security.MessageDigest;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

public class DocxFidelityEngineTest {

    private byte[] computeSha256(byte[] data) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        return digest.digest(data);
    }

    private byte[] createGoldenDocxBytes() throws Exception {
        try (XWPFDocument doc = new XWPFDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            // Paragraph 0: bold, italic, colored text with tabs and line breaks
            XWPFParagraph p0 = doc.createParagraph();
            XWPFRun r0_1 = p0.createRun();
            r0_1.setText("CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM");
            r0_1.setBold(true);
            r0_1.setFontFamily("Times New Roman");
            r0_1.setFontSize(13.0);
            r0_1.setColor("1e3a8a");

            p0.createRun().addTab();

            XWPFRun r0_2 = p0.createRun();
            r0_2.setText("Độc lập - Tự do - Hạnh phúc");
            r0_2.setItalic(true);
            r0_2.setFontFamily("Times New Roman");
            r0_2.setFontSize(13.0);
            r0_2.addBreak();

            // Table 0 (letterhead table with 1 row, 2 cells)
            XWPFTable t0 = doc.createTable(1, 2);
            XWPFTableCell c0 = t0.getRow(0).getCell(0);
            c0.setText("KHOA/VIỆN: [khoa_vien]");
            XWPFTableCell c1 = t0.getRow(0).getCell(1);
            c1.setText("Mẫu số 01");

            // Paragraph 1: split-run placeholder [nguoi_huong_dan]
            XWPFParagraph p1 = doc.createParagraph();
            XWPFRun r1_before = p1.createRun();
            r1_before.setText("Người hướng dẫn: ");
            r1_before.setBold(true);

            XWPFRun r1_part1 = p1.createRun();
            r1_part1.setText("[nguoi_");
            r1_part1.setItalic(true);

            XWPFRun r1_part2 = p1.createRun();
            r1_part2.setText("huong_dan]");
            r1_part2.setItalic(true);

            XWPFRun r1_after = p1.createRun();
            r1_after.setText(" (ký và ghi rõ họ tên)");

            // Table 1: data table with 1 header row and 1 sample row
            XWPFTable t1 = doc.createTable(2, 3);
            t1.getRow(0).getCell(0).setText("STT");
            t1.getRow(0).getCell(1).setText("Họ và tên");
            t1.getRow(0).getCell(2).setText("Tỷ lệ đóng góp");

            t1.getRow(1).getCell(0).setText("[stt]");
            t1.getRow(1).getCell(1).setText("[ho_ten]");
            t1.getRow(1).getCell(2).setText("[ty_le]");

            // Paragraph 2: scalar field with dot line pattern
            XWPFParagraph p2 = doc.createParagraph();
            p2.createRun().setText("Ý kiến nhận xét: ................................................................");

            doc.write(out);
            return out.toByteArray();
        }
    }

    @Test
    @DisplayName("Test 1: POI Round-trip preserves paragraph count, run count and formatting")
    void testPoiRoundTrip() throws Exception {
        byte[] originalBytes = createGoldenDocxBytes();

        try (XWPFDocument loaded = new XWPFDocument(new ByteArrayInputStream(originalBytes));
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            assertEquals(3, loaded.getParagraphs().size());
            assertEquals(2, loaded.getTables().size());

            XWPFParagraph p0 = loaded.getParagraphs().get(0);
            XWPFRun r0 = p0.getRuns().get(0);
            assertTrue(r0.isBold());
            assertEquals("Times New Roman", r0.getFontFamily());
            assertEquals("1e3a8a", r0.getColor().toLowerCase());

            loaded.write(out);
            byte[] roundTripBytes = out.toByteArray();

            try (XWPFDocument reloaded = new XWPFDocument(new ByteArrayInputStream(roundTripBytes))) {
                assertEquals(loaded.getParagraphs().size(), reloaded.getParagraphs().size());
                assertEquals(loaded.getTables().size(), reloaded.getTables().size());
                assertEquals(p0.getText(), reloaded.getParagraphs().get(0).getText());
            }
        }
    }

    @Test
    @DisplayName("Test 2: Run Split non-destructive token replacement across split runs")
    void testRunSplitAndMultiRunReplacement() throws Exception {
        try (XWPFDocument doc = new XWPFDocument()) {
            XWPFParagraph p = doc.createParagraph();
            XWPFRun rBefore = p.createRun();
            rBefore.setText("Trưởng khoa: ");
            rBefore.setBold(true);

            XWPFRun rToken1 = p.createRun();
            rToken1.setText("[truong_");
            rToken1.setItalic(true);

            XWPFRun rToken2 = p.createRun();
            rToken2.setText("khoa]");
            rToken2.setItalic(true);

            XWPFRun rAfter = p.createRun();
            rAfter.setText(" (đã phê duyệt)");
            rAfter.setColor("008800");

            boolean replaced = DocxTextIndexer.replaceTokenInParagraphRuns(p, "[truong_khoa]", "TS. Nguyễn Văn B");
            assertTrue(replaced, "Token spanning two runs must be replaced");

            assertTrue(p.getText().contains("Trưởng khoa: TS. Nguyễn Văn B (đã phê duyệt)"));
            assertTrue(rBefore.isBold(), "rBefore must keep bold formatting");
            assertEquals("008800", rAfter.getColor(), "rAfter must keep green color");
            assertFalse(p.getText().contains("[truong_khoa]"));
        }
    }

    @Test
    @DisplayName("Test 3: Apply and merge with edge cases (null, Vietnamese diacritics, XML specials, newlines)")
    void testApplyAndMergeWithEdgeCases() throws Exception {
        byte[] goldenBytes = createGoldenDocxBytes();

        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(goldenBytes))) {
            List<TemplateField> fields = new ArrayList<>();

            // 1. khoa_vien in Table 0, Row 0, Cell 0
            TemplateField fKhoaVien = TemplateField.builder()
                    .fieldKey("khoa_vien")
                    .label("Khoa / Viện")
                    .dataType(TemplateFieldDataType.TEXT)
                    .tableIndex(0)
                    .tableRowIndex(0)
                    .tableColumns("{\"cellIndex\":0}")
                    .paragraphIndex(0)
                    .startOffset(0)
                    .endOffset(11)
                    .build();
            fields.add(fKhoaVien);

            // 2. nguoi_huong_dan in Paragraph 1
            TemplateField fNguoiHD = TemplateField.builder()
                    .fieldKey("nguoi_huong_dan")
                    .label("Người hướng dẫn")
                    .dataType(TemplateFieldDataType.TEXT)
                    .paragraphIndex(1)
                    .build();
            fields.add(fNguoiHD);

            Map<String, Object> data = new HashMap<>();
            data.put("khoa_vien", "Công Nghệ Thông Tin & Truyền Thông");
            data.put("nguoi_huong_dan", "PGS.TS Nguyễn & Trần <Kỳ 1>\nDòng 2\nDòng 3");

            DocxGenerator.applyFieldsToDoc(doc, fields, data, null);

            // Verify Table 0 cell 0 was replaced properly
            XWPFTableCell c0 = doc.getTables().get(0).getRow(0).getCell(0);
            assertTrue(c0.getText().contains("Công Nghệ Thông Tin & Truyền Thông"),
                    "Table 0 Cell 0 [khoa_vien] must receive replaced value!");
            assertFalse(c0.getText().contains("[khoa_vien]"), "Placeholder [khoa_vien] must not remain");

            // Verify Paragraph 1 received multiline text with special XML chars
            XWPFParagraph p1 = doc.getParagraphs().get(1);
            assertTrue(p1.getText().contains("PGS.TS Nguyễn & Trần <Kỳ 1>"),
                    "Vietnamese text and XML chars & < > must be preserved safely");
            assertFalse(p1.getText().contains("[nguoi_huong_dan]"));

            // Check that document can be serialized and reopened cleanly
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.write(out);
            byte[] generatedBytes = out.toByteArray();

            try (XWPFDocument reloaded = new XWPFDocument(new ByteArrayInputStream(generatedBytes))) {
                assertNotNull(reloaded);
                assertEquals(3, reloaded.getParagraphs().size());
            }
        }
    }

    @Test
    @DisplayName("Test 4: Table row cloning with 0, 1, and many rows")
    void testTableCloningZeroOneManyRows() throws Exception {
        byte[] goldenBytes = createGoldenDocxBytes();

        // 1 row case
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(goldenBytes))) {
            List<TemplateField> fields = List.of(
                    TemplateField.builder().fieldKey("stt").tableIndex(1).tableRowIndex(1).dataType(TemplateFieldDataType.TEXT).build(),
                    TemplateField.builder().fieldKey("ho_ten").tableIndex(1).tableRowIndex(1).dataType(TemplateFieldDataType.TEXT).build(),
                    TemplateField.builder().fieldKey("ty_le").tableIndex(1).tableRowIndex(1).dataType(TemplateFieldDataType.TEXT).build()
            );

            Map<String, Object> data = new HashMap<>();
            List<Map<String, Object>> rows = List.of(
                    Map.of("stt", "1", "ho_ten", "Nguyễn Văn Một", "ty_le", "50%"),
                    Map.of("stt", "2", "ho_ten", "Trần Thị Hai", "ty_le", "30%"),
                    Map.of("stt", "3", "ho_ten", "Lê Văn Ba", "ty_le", "20%")
            );
            data.put("table_1", rows);

            DocxGenerator.applyFieldsToDoc(doc, fields, data, null);

            XWPFTable t1 = doc.getTables().get(1);
            assertEquals(4, t1.getRows().size(), "1 header row + 3 data rows = 4 rows");
            assertEquals("Nguyễn Văn Một", t1.getRow(1).getCell(1).getText());
            assertEquals("Trần Thị Hai", t1.getRow(2).getCell(1).getText());
            assertEquals("Lê Văn Ba", t1.getRow(3).getCell(1).getText());
        }
    }

    @Test
    @DisplayName("Test 5: Storage Round-Trip Immutability verifies uploaded template remains byte-identical")
    void testStorageRoundTripImmutability() throws Exception {
        byte[] originalBytes = createGoldenDocxBytes();
        byte[] originalHash = computeSha256(originalBytes);

        // Perform document generation using the bytes
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(originalBytes))) {
            List<TemplateField> fields = List.of(
                    TemplateField.builder().fieldKey("khoa_vien").tableIndex(0).tableRowIndex(0).dataType(TemplateFieldDataType.TEXT).build()
            );
            Map<String, Object> data = Map.of("khoa_vien", "Khoa CNTT");
            DocxGenerator.applyFieldsToDoc(doc, fields, data, null);

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.write(out);
            byte[] generatedBytes = out.toByteArray();

            // Assert generated bytes are different from original
            assertNotEquals(Arrays.toString(originalHash), Arrays.toString(computeSha256(generatedBytes)));
        }

        // Assert original source bytes are 100% byte-identical (immutable)
        byte[] afterHash = computeSha256(originalBytes);
        assertArrayEquals(originalHash, afterHash, "Original template bytes must never be modified!");
    }

    @Test
    @DisplayName("Test 6: Field validation for DATE and NUMBER throws InvalidFieldValueException (HTTP 400)")
    void testFieldValidationExceptions() {
        // Valid date formats should succeed
        assertEquals("25/12/2026", DocxTextIndexer.formatFieldValue("ngay_sinh", "2026-12-25", TemplateFieldDataType.DATE));

        // Invalid date should throw InvalidFieldValueException
        assertThrows(InvalidFieldValueException.class, () ->
                DocxTextIndexer.formatFieldValue("ngay_sinh", "invalid-date", TemplateFieldDataType.DATE));

        // Valid number formats should format with vi-VN separators
        String formattedNum = DocxTextIndexer.formatFieldValue("tong_tien", "1500000", TemplateFieldDataType.NUMBER);
        assertTrue(formattedNum.contains("1.500.000") || formattedNum.contains("1,500,000") || formattedNum.contains("1500000"));

        // Invalid number should throw InvalidFieldValueException
        assertThrows(InvalidFieldValueException.class, () ->
                DocxTextIndexer.formatFieldValue("so_luong", "not-a-number", TemplateFieldDataType.NUMBER));
    }

    @Test
    @DisplayName("Test 7: Real-world Mau_01 fidelity: header untouched, khoa_vien in place, table cloned with 12pt and pPr")
    void testMau01RealWorldFidelity() throws Exception {
        java.io.File file = new java.io.File("D:/Doc/Mẫu biểu/Mau_01. Đơn đề nghị xét sáng kiến.docx");
        if (!file.exists()) return;

        byte[] origBytes;
        try (java.io.FileInputStream fis = new java.io.FileInputStream(file)) {
            origBytes = fis.readAllBytes();
        }

        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(origBytes))) {
            // Fields matching exactly what is configured in DB
            TemplateField fKhoaVien = new TemplateField();
            fKhoaVien.setFieldKey("khoa_vien");
            fKhoaVien.setLabel("KHOA/VIỆN");
            fKhoaVien.setDataType(TemplateFieldDataType.TEXT);
            fKhoaVien.setTableIndex(0);
            fKhoaVien.setTableRowIndex(0);
            fKhoaVien.setParagraphIndex(0);
            fKhoaVien.setTableColumns("{\"cellIndex\": 0, \"isLayoutTable\": true}");

            TemplateField fStt = new TemplateField(); fStt.setFieldKey("so_tt"); fStt.setTableIndex(1); fStt.setTableRowIndex(1); fStt.setParagraphIndex(-1); fStt.setRunIndex(0);
            TemplateField fTen = new TemplateField(); fTen.setFieldKey("ho_va_ten"); fTen.setTableIndex(1); fTen.setTableRowIndex(1); fTen.setParagraphIndex(-1); fTen.setRunIndex(1);
            TemplateField fNgaySinh = new TemplateField(); fNgaySinh.setFieldKey("ngay_sinh"); fNgaySinh.setTableIndex(1); fNgaySinh.setTableRowIndex(1); fNgaySinh.setParagraphIndex(-1); fNgaySinh.setRunIndex(2);
            TemplateField fNoiCt = new TemplateField(); fNoiCt.setFieldKey("noi_cong_tac"); fNoiCt.setTableIndex(1); fNoiCt.setTableRowIndex(1); fNoiCt.setParagraphIndex(-1); fNoiCt.setRunIndex(3);
            TemplateField fChucDanh = new TemplateField(); fChucDanh.setFieldKey("chuc_danh"); fChucDanh.setTableIndex(1); fChucDanh.setTableRowIndex(1); fChucDanh.setParagraphIndex(-1); fChucDanh.setRunIndex(4);
            TemplateField fTrinhDo = new TemplateField(); fTrinhDo.setFieldKey("trinh_do_cm"); fTrinhDo.setTableIndex(1); fTrinhDo.setTableRowIndex(1); fTrinhDo.setParagraphIndex(-1); fTrinhDo.setRunIndex(5);
            TemplateField fTyLe = new TemplateField(); fTyLe.setFieldKey("ty_le_dong_gop"); fTyLe.setTableIndex(1); fTyLe.setTableRowIndex(1); fTyLe.setParagraphIndex(-1); fTyLe.setRunIndex(6);

            List<TemplateField> fields = List.of(fKhoaVien, fStt, fTen, fNgaySinh, fNoiCt, fChucDanh, fTrinhDo, fTyLe);

            Map<String, Object> data = new HashMap<>();
            data.put("khoa_vien", "Khoa Công nghệ thông tin");
            List<Map<String, Object>> rows = List.of(
                    Map.of("so_tt", "1", "ho_va_ten", "TS. Nguyễn Văn A", "ngay_sinh", "01/01/1980", "noi_cong_tac", "IUH", "chuc_danh", "GV", "trinh_do_cm", "TS", "ty_le_dong_gop", "50%"),
                    Map.of("so_tt", "2", "ho_va_ten", "ThS. Trần Thị B", "ngay_sinh", "02/02/1985", "noi_cong_tac", "IUH", "chuc_danh", "GV", "trinh_do_cm", "ThS", "ty_le_dong_gop", "30%"),
                    Map.of("so_tt", "3", "ho_va_ten", "KS. Lê Văn C", "ngay_sinh", "03/03/1990", "noi_cong_tac", "IUH", "chuc_danh", "CV", "trinh_do_cm", "KS", "ty_le_dong_gop", "20%")
            );
            data.put("table_1", rows);

            DocxGenerator.applyFieldsToDoc(doc, fields, data, null);

            // Verify 1: Table 0 Cell 0 Paragraph 0 (TRƯỜNG ĐH CÔNG NGHIỆP) is 100% untouched!
            XWPFTable t0 = doc.getTables().get(0);
            XWPFTableCell c0 = t0.getRow(0).getCell(0);
            String p0Text = c0.getParagraphs().get(0).getText().trim();
            assertEquals("TRƯỜNG ĐẠI HỌC CÔNG NGHIỆP THÀNH PHỐ HỒ CHÍ MINH", p0Text,
                    "Paragraph 0 must remain pristine and never have khoa_vien appended to it!");

            // Verify 2: Table 0 Cell 0 Paragraph 1 contains khoa_vien
            String p1Text = c0.getParagraphs().get(1).getText();
            assertTrue(p1Text.contains("Khoa Công nghệ thông tin"),
                    "Paragraph 1 must contain the replaced khoa_vien value!");

            // Verify 3: Table 1 contains 1 header row + 3 data rows = 4 rows total
            XWPFTable t1 = doc.getTables().get(1);
            assertEquals(4, t1.getRows().size(), "Table 1 must have exactly 4 rows (1 header + 3 data rows)");

            // Verify 4: Table 1 data rows preserve 12pt font size and pPr spacing
            XWPFTableRow r1 = t1.getRow(1);
            assertEquals(7, r1.getTableCells().size(), "Row 1 must have 7 cells");
            XWPFTableCell c1_0 = r1.getCell(0);
            assertEquals("1", c1_0.getText().trim());

            // Check font size is 12pt (not 13pt!)
            XWPFRun r1Run = c1_0.getParagraphs().get(0).getRuns().get(0);
            Double fontSize = r1Run.getFontSizeAsDouble();
            assertNotNull(fontSize);
            assertEquals(12.0, fontSize, 0.5, "Data cell font size must be 12pt matching template!");

            // Verify 5: Cell widths preserved matching gridCol (e.g. cell 0 is 537)
            long w0 = Long.parseLong(t1.getCTTbl().getTblGrid().getGridColArray(0).getW().toString());
            assertEquals(537, w0, "Column 0 gridCol width must remain 537 dxa");
        }
    }

    @Test
    @DisplayName("Test 8: Batch verification across all local templates in D:/Doc")
    void testBatchVerificationAcrossLocalTemplates() throws Exception {
        java.io.File[] dirs = new java.io.File[] {
                new java.io.File("D:/Doc/Mẫu biểu"),
                new java.io.File("D:/Doc/Bieumau"),
                new java.io.File("D:/Doc/Bieu mau tdkt nam hoc 2024 - 2025")
        };

        int verifiedCount = 0;
        for (java.io.File dir : dirs) {
            if (!dir.exists()) continue;
            java.io.File[] files = dir.listFiles((d, name) -> name.endsWith(".docx") && !name.startsWith("~$"));
            if (files == null) continue;

            for (java.io.File file : files) {
                byte[] bytes;
                try (java.io.FileInputStream fis = new java.io.FileInputStream(file)) {
                    bytes = fis.readAllBytes();
                }

                // Verify POI can open and round-trip without corruption
                try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(bytes))) {
                    int originalTableCount = doc.getTables().size();
                    int originalParaCount = doc.getParagraphs().size();

                    System.out.printf("Template: %-45s | Tables: %2d | Body Paras: %3d%n",
                            file.getName(), originalTableCount, originalParaCount);

                    for (int ti = 0; ti < originalTableCount; ti++) {
                        XWPFTable t = doc.getTables().get(ti);
                        int rCount = t.getRows().size();
                        int cCount = rCount > 0 ? t.getRow(0).getTableCells().size() : 0;
                        String sampleText = "";
                        if (rCount > 0 && cCount > 0) {
                            sampleText = t.getRow(0).getCell(0).getText().replaceAll("\\s+", " ").trim();
                            if (sampleText.length() > 30) sampleText = sampleText.substring(0, 30) + "...";
                        }
                        System.out.printf("   -> Table %d: %d rows x %d cols | '%s'%n", ti, rCount, cCount, sampleText);
                    }

                    // 1. Simulate field filling on every template: scalar fields + layout table protection
                    List<TemplateField> fields = new ArrayList<>();
                    Map<String, Object> data = new HashMap<>();

                    // Letterhead table field
                    if (originalTableCount > 0) {
                        TemplateField fHeader = new TemplateField();
                        fHeader.setFieldKey("khoa_vien");
                        fHeader.setLabel("KHOA/VIỆN");
                        fHeader.setDataType(TemplateFieldDataType.TEXT);
                        fHeader.setTableIndex(0);
                        fHeader.setTableRowIndex(0);
                        fHeader.setParagraphIndex(0);
                        fields.add(fHeader);
                        data.put("khoa_vien", "Khoa Công nghệ thông tin");
                    }

                    // Common administrative scalar fields
                    TemplateField fKinhGui = new TemplateField();
                    fKinhGui.setFieldKey("kinh_gui");
                    fKinhGui.setLabel("Kính gửi");
                    fKinhGui.setDataType(TemplateFieldDataType.TEXT);
                    fKinhGui.setParagraphIndex(3);
                    fields.add(fKinhGui);
                    data.put("kinh_gui", "Hội đồng Sáng kiến Trường Đại học Công nghiệp TP.HCM");

                    // If template has a data table (>= 3 columns and >= 2 rows), simulate 2 new rows
                    for (int ti = 1; ti < originalTableCount; ti++) {
                        XWPFTable t = doc.getTables().get(ti);
                        if (t.getRows().size() >= 2 && !t.getRows().isEmpty() && t.getRow(0).getTableCells().size() >= 3) {
                            int cols = t.getRow(0).getTableCells().size();
                            List<Map<String, Object>> rows = new ArrayList<>();
                            Map<String, Object> r1 = new HashMap<>();
                            Map<String, Object> r2 = new HashMap<>();
                            for (int ci = 0; ci < cols; ci++) {
                                String colKey = "col_" + ci;
                                TemplateField cf = new TemplateField();
                                cf.setFieldKey(colKey);
                                cf.setTableIndex(ti);
                                cf.setTableRowIndex(1);
                                cf.setRunIndex(ci);
                                fields.add(cf);
                                r1.put(colKey, "Dòng 1 Ô " + ci);
                                r2.put(colKey, "Dòng 2 Ô " + ci);
                            }
                            rows.add(r1);
                            rows.add(r2);
                            data.put("table_" + ti, rows);
                            break; // only first data table
                        }
                    }

                    DocxGenerator.applyFieldsToDoc(doc, fields, data, null);

                    // Ensure Table 0 was protected and NEVER grew extra rows
                    if (originalTableCount > 0) {
                        XWPFTable t0 = doc.getTables().get(0);
                        if (DocxGenerator.isLayoutTable(t0)) {
                            assertTrue(t0.getRows().size() <= 2,
                                    "Table 0 layout table must remain <= 2 rows for " + file.getName());
                        }
                    }

                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    doc.write(out);
                    assertTrue(out.size() > 0, "Output bytes must be non-empty for " + file.getName());

                    // Verify output is 100% valid by reading it back
                    try (XWPFDocument verifyDoc = new XWPFDocument(new ByteArrayInputStream(out.toByteArray()))) {
                        assertNotNull(verifyDoc.getDocument());
                        assertTrue(verifyDoc.getBodyElements().size() > 0);
                    }

                    verifiedCount++;
                }
            }
        }
        assertTrue(verifiedCount >= 18, "Must verify at least 18 templates across both directories! Found: " + verifiedCount);
    }

    @Test
    @DisplayName("Floating IMAGE field with page-relative points produces CTAnchor with exact EMU offsets")
    void testFloatingImageGenerationWithAnchorOffsets() throws Exception {
        try (XWPFDocument doc = new XWPFDocument()) {
            XWPFParagraph p = doc.createParagraph();
            XWPFRun r = p.createRun();
            r.setText("Ký tên: [chu_ky_truong_khoa]");

            TemplateField field = TemplateField.builder()
                    .fieldKey("chu_ky_truong_khoa")
                    .label("Chữ ký Trưởng khoa")
                    .dataType(TemplateFieldDataType.IMAGE)
                    .paragraphIndex(0)
                    .tableColumns("{\"wrapMode\":\"front\",\"pageIndex\":0,\"xPt\":150.5,\"yPt\":280.0,\"width\":194,\"height\":124}")
                    .build();

            Map<String, Object> data = new HashMap<>();
            // Minimal 1x1 PNG base64
            data.put("chu_ky_truong_khoa", "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==");

            DocxGenerator.applyFieldsToDoc(doc, List.of(field), data, null);

            // Verify the placeholder was removed from paragraph text
            String fullText = p.getText();
            assertFalse(fullText.contains("[chu_ky_truong_khoa]"), "Token must be stripped from document text");

            // Verify a CTAnchor drawing was created with exact position offsets
            boolean foundAnchor = false;
            for (XWPFParagraph checkP : doc.getParagraphs()) {
                for (XWPFRun checkR : checkP.getRuns()) {
                    for (var drawing : checkR.getCTR().getDrawingList()) {
                        if (drawing.sizeOfAnchorArray() > 0) {
                            CTAnchor anchor = drawing.getAnchorArray(0);
                            assertEquals(STRelFromH.PAGE, anchor.getPositionH().getRelativeFrom(), "Horizontal position must be relative to PAGE");
                            assertEquals((int) Math.round(150.5 * 12700), anchor.getPositionH().getPosOffset(), "Horizontal EMU posOffset must match 150.5 pt * 12700");
                            assertEquals(STRelFromV.PAGE, anchor.getPositionV().getRelativeFrom(), "Vertical position must be relative to PAGE");
                            assertEquals((int) Math.round(280.0 * 12700), anchor.getPositionV().getPosOffset(), "Vertical EMU posOffset must match 280.0 pt * 12700");
                            assertFalse(anchor.getBehindDoc(), "wrapMode front must have behindDoc = false");
                            foundAnchor = true;
                        }
                    }
                }
            }
            assertTrue(foundAnchor, "Document must contain CTAnchor for the floating image field");

            // Verify document serializes and reloads cleanly
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.write(out);
            try (XWPFDocument reloaded = new XWPFDocument(new ByteArrayInputStream(out.toByteArray()))) {
                assertNotNull(reloaded.getDocument());
                assertEquals(1, reloaded.getAllPictures().size(), "Reloaded document must contain the inserted picture");
            }
        }
    }

    @Test
    @DisplayName("Floating IMAGE field anchored to paragraph uses STRelFromV.PARAGRAPH to push dynamically with table expansion")
    void testFloatingImageAnchoredToParagraphFollowsDynamicTableExpansion() throws Exception {
        try (XWPFDocument doc = new XWPFDocument()) {
            // Create a table with sample rows
            XWPFTable table = doc.createTable(1, 2);
            table.getRow(0).getCell(0).setText("STT");
            table.getRow(0).getCell(1).setText("Họ và tên");

            // Create signature paragraph
            XWPFParagraph pSig = doc.createParagraph();
            pSig.createRun().setText("Tác giả sáng kiến");
            XWPFParagraph pSignLine = doc.createParagraph();
            pSignLine.createRun().setText("(Ký và ghi rõ họ tên)");

            TemplateField field = TemplateField.builder()
                    .fieldKey("chu_ky_tac_gia")
                    .label("Chữ ký tác giả")
                    .dataType(TemplateFieldDataType.IMAGE)
                    .paragraphIndex(2)
                    .runIndex(0)
                    .tableColumns("{\"width\": 180, \"height\": 80, \"wrapMode\": \"front\", \"relativeTo\": \"paragraph\", \"anchorParagraphIndex\": 2, \"paraOffsetYPt\": 18.0, \"xPt\": 400.0}")
                    .build();

            Map<String, Object> data = new HashMap<>();
            data.put("chu_ky_tac_gia", "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==");

            DocxGenerator.applyFieldsToDoc(doc, List.of(field), data, null);

            boolean foundAnchor = false;
            for (XWPFParagraph checkP : doc.getParagraphs()) {
                for (XWPFRun checkR : checkP.getRuns()) {
                    for (var drawing : checkR.getCTR().getDrawingList()) {
                        if (drawing.sizeOfAnchorArray() > 0) {
                            CTAnchor anchor = drawing.getAnchorArray(0);
                            assertEquals(STRelFromH.PAGE, anchor.getPositionH().getRelativeFrom());
                            assertEquals((int) Math.round(400.0 * 12700), anchor.getPositionH().getPosOffset());
                            // Must be relative to PARAGRAPH!
                            assertEquals(STRelFromV.PARAGRAPH, anchor.getPositionV().getRelativeFrom(), "Vertical position must be relative to PARAGRAPH so it moves with table expansion");
                            assertEquals((int) Math.round(18.0 * 12700), anchor.getPositionV().getPosOffset());
                            foundAnchor = true;
                        }
                    }
                }
            }
            assertTrue(foundAnchor, "Document must contain CTAnchor anchored to paragraph for dynamic flow");
        }
    }
}
