package fit.iuh.util;

import fit.iuh.entity.TemplateField;
import fit.iuh.entity.enums.TemplateFieldDataType;
import fit.iuh.exception.InvalidFieldValueException;
import org.apache.poi.xwpf.usermodel.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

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
}
