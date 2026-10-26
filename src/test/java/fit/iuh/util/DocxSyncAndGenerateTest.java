package fit.iuh.util;

import fit.iuh.entity.TemplateField;
import fit.iuh.entity.enums.TemplateFieldDataType;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

public class DocxSyncAndGenerateTest {

    @Test
    public void testSyncHtmlToDocxWithBadgesAndFormatting() throws Exception {
        // Sample HTML from VisualTemplateEditor containing:
        // - Paragraph with bold, italic, color
        // - A variable badge [ten_de_tai]
        // - A table with variable badge [nguoi_huong_dan]
        String sampleHtml = "<div class=\"docx-preview\">"
                + "<p style=\"text-align: center;\"><span style=\"font-weight: bold; font-size: 14pt; color: #21409A;\">BỘ GIÁO DỤC VÀ ĐÀO TẠO</span></p>"
                + "<p style=\"text-align: left;\"><span style=\"font-weight: bold;\">Tên đề tài: </span>"
                + "<span class=\"template-variable-badge\" data-field-id=\"f1\" data-field-key=\"ten_de_tai\">[ten_de_tai]</span>"
                + "</p>"
                + "<table class=\"docx-table\" style=\"border-collapse: collapse; width: 100%;\">"
                + "<tr>"
                + "<td style=\"border: 1px solid #000; padding: 4px;\"><p>Người hướng dẫn:</p></td>"
                + "<td style=\"border: 1px solid #000; padding: 4px;\"><p>"
                + "<span class=\"template-variable-badge\" data-field-id=\"f2\" data-field-key=\"nguoi_huong_dan\">[nguoi_huong_dan]</span>"
                + "</p></td>"
                + "</tr>"
                + "</table>"
                + "</div>";

        try (XWPFDocument doc = new XWPFDocument()) {
            DocxGenerator.syncHtmlToDocx(doc, sampleHtml);

            // Verify document structure
            assertEquals(2, doc.getParagraphs().size());
            assertEquals(1, doc.getTables().size());

            // Check paragraph 0
            XWPFParagraph p0 = doc.getParagraphs().get(0);
            assertEquals("BỘ GIÁO DỤC VÀ ĐÀO TẠO", p0.getText());

            // Check paragraph 1 contains [ten_de_tai]
            XWPFParagraph p1 = doc.getParagraphs().get(1);
            assertTrue(p1.getText().contains("[ten_de_tai]"));

            // Check table contains [nguoi_huong_dan]
            XWPFTable table = doc.getTables().get(0);
            assertEquals(1, table.getRows().size());
            assertEquals(2, table.getRow(0).getTableCells().size());
            assertTrue(table.getRow(0).getCell(1).getText().contains("[nguoi_huong_dan]"));

            // Now test applyFieldsToDoc replacing the placeholders
            List<TemplateField> fields = new ArrayList<>();
            fields.add(TemplateField.builder()
                    .fieldKey("ten_de_tai")
                    .label("Tên đề tài")
                    .dataType(TemplateFieldDataType.TEXT)
                    .build());
            fields.add(TemplateField.builder()
                    .fieldKey("nguoi_huong_dan")
                    .label("Người hướng dẫn")
                    .dataType(TemplateFieldDataType.TEXT)
                    .build());

            Map<String, Object> data = new HashMap<>();
            data.put("ten_de_tai", "Nghiên cứu ứng dụng AI trong quản trị sáng kiến");
            data.put("nguoi_huong_dan", "TS. Nguyễn Văn A");

            DocxGenerator.applyFieldsToDoc(doc, fields, data, null);

            // Verify placeholders were substituted with real data
            assertEquals("Tên đề tài: Nghiên cứu ứng dụng AI trong quản trị sáng kiến", p1.getText());
            assertEquals("TS. Nguyễn Văn A", table.getRow(0).getCell(1).getText());

            // Test serializing and reloading docx
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            doc.write(baos);
            byte[] bytes = baos.toByteArray();
            assertTrue(bytes.length > 0);

            try (XWPFDocument reloaded = new XWPFDocument(new ByteArrayInputStream(bytes))) {
                assertEquals(2, reloaded.getParagraphs().size());
                assertEquals(1, reloaded.getTables().size());
                assertEquals("Tên đề tài: Nghiên cứu ứng dụng AI trong quản trị sáng kiến", reloaded.getParagraphs().get(1).getText());
                assertEquals("TS. Nguyễn Văn A", reloaded.getTables().get(0).getRow(0).getCell(1).getText());
            }
        }
    }

    @Test
    public void testInspectOriginalDocxDetailed() throws Exception {
        java.io.File dir = new java.io.File("D:/KLTN/KLTN-BE/storage/templates");
        java.util.List<java.io.File> files = new java.util.ArrayList<>();
        findDocxFiles(dir, files);
        for (java.io.File file : files) {
            try (java.io.FileInputStream fis = new java.io.FileInputStream(file);
                 XWPFDocument doc = new XWPFDocument(fis)) {
                String fullText = "";
                for (XWPFParagraph p : doc.getParagraphs()) fullText += p.getText() + " ";
                for (XWPFTable t : doc.getTables()) fullText += t.getText() + " ";
                if (fullText.contains("TÊN ĐƠN VỊ") || fullText.contains("TEN DON VI") || fullText.contains("TRƯỞNG ĐƠN VỊ") || fullText.contains("TRUONG DON VI")) {
                    System.out.println("\n>>> MATCH FOUND: " + file.getAbsolutePath());
                    System.out.println("Tables count: " + doc.getTables().size());
                    for (int ti = 0; ti < doc.getTables().size(); ti++) {
                        XWPFTable tbl = doc.getTables().get(ti);
                        System.out.println("Table " + ti + " rows=" + tbl.getRows().size());
                        for (int r = 0; r < tbl.getRows().size(); r++) {
                            XWPFTableRow row = tbl.getRow(r);
                            for (int c = 0; c < row.getTableCells().size(); c++) {
                                XWPFTableCell cell = row.getCell(c);
                                String tcW = "";
                                if (cell.getCTTc() != null && cell.getCTTc().getTcPr() != null && cell.getCTTc().getTcPr().getTcW() != null) {
                                    tcW = "tcW=" + cell.getCTTc().getTcPr().getTcW().getW();
                                }
                                System.out.println("  Cell[" + r + "," + c + "] " + tcW + " text: '" + cell.getText().replace("\n", " ").trim() + "'");
                                for (int pi = 0; pi < cell.getParagraphs().size(); pi++) {
                                    XWPFParagraph cp = cell.getParagraphs().get(pi);
                                    String jc = "";
                                    if (cp.getCTP() != null && cp.getCTP().getPPr() != null && cp.getCTP().getPPr().getJc() != null) {
                                        jc = "jc=" + cp.getCTP().getPPr().getJc().getVal();
                                    }
                                    System.out.println("    p[" + pi + "] (align=" + cp.getAlignment() + ", " + jc + "): '" + cp.getText() + "'");
                                    for (int ri = 0; ri < cp.getRuns().size(); ri++) {
                                        XWPFRun cr = cp.getRuns().get(ri);
                                        boolean hasPict = cr.getCTR() != null && cr.getCTR().sizeOfPictArray() > 0;
                                        boolean hasDrawing = cr.getCTR() != null && cr.getCTR().sizeOfDrawingArray() > 0;
                                        System.out.println("      r[" + ri + "]: '" + cr.text() + "' bold=" + cr.isBold() + " italic=" + cr.isItalic() + " pict=" + hasPict + " drawing=" + hasDrawing);
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
    }

    @Test
    public void testFixWhitespaceAndTableCellsAndColonSpace() throws Exception {
        String testHtml = "<div class=\"docx-preview\">"
                + "<table class=\"docx-table docx-table-borderless\" style=\"border-collapse: collapse; width: 100%; border: none;\">"
                + "<tr>"
                + "<td style=\"border: none; padding: 4px;\">"
                + "<span data-t=\"0\" data-row=\"0\" data-cell=\"0\">"
                + "<div style=\"text-align: center;\">TRƯỜNG ĐẠI HỌC CÔNG NGHIỆP</div>"
                + "<div style=\"text-align: center;\">THÀNH PHỐ HỒ CHÍ MINH</div>"
                + "<div style=\"text-align: center;\">TÊN ĐƠN VỊ</div>"
                + "</span>"
                + "</td>"
                + "</tr>"
                + "</table>"
                + "<p><span data-p=\"1\" data-r=\"0\">&#9;</span><span data-p=\"1\" data-r=\"1\">Giới tính: </span></p>"
                + "<p><span data-p=\"2\" data-r=\"0\">        </span><span data-p=\"2\" data-r=\"1\">Dân tộc, tôn giáo:</span></p>"
                + "<p><span data-p=\"3\" data-r=\"0\">Sinh ngày, tháng, năm:</span>"
                + "<span class=\"template-variable-badge\" data-field-id=\"f1\" data-field-key=\"sinh_ngay_thang_nam\">[sinh_ngay_thang_nam]</span>&#9;</p>"
                + "</div>";

        try (XWPFDocument doc = new XWPFDocument()) {
            DocxGenerator.syncHtmlToDocx(doc, testHtml);

            // 1. Verify table cell has 3 separate paragraphs, NOT smashed!
            assertEquals(1, doc.getTables().size());
            XWPFTable table = doc.getTables().get(0);
            XWPFTableCell cell = table.getRow(0).getCell(0);
            assertEquals(3, cell.getParagraphs().size(), "Cell must have 3 paragraphs for the 3 div lines");
            assertEquals("TRƯỜNG ĐẠI HỌC CÔNG NGHIỆP", cell.getParagraphs().get(0).getText().trim());
            assertEquals("THÀNH PHỐ HỒ CHÍ MINH", cell.getParagraphs().get(1).getText().trim());
            assertEquals("TÊN ĐƠN VỊ", cell.getParagraphs().get(2).getText().trim());

            // Verify borderless table borders
            if (table.getCTTbl() != null && table.getCTTbl().getTblPr() != null && table.getCTTbl().getTblPr().getTblBorders() != null) {
                org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblBorders b = table.getCTTbl().getTblPr().getTblBorders();
                if (b.isSetTop()) {
                    assertEquals(org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.NONE, b.getTop().getVal());
                }
            }

            // 2. Verify paragraph whitespace stripping:
            // P[0] was &#9;Giới tính: -> must be "Giới tính: " (no tab)
            XWPFParagraph p0 = doc.getParagraphs().get(0);
            assertFalse(p0.getText().startsWith("\t"), "P0 should not start with tab");
            assertEquals("Giới tính:", p0.getText());

            // P[1] was 8 spaces + Dân tộc, tôn giáo: -> must be "Dân tộc, tôn giáo:" (no leading spaces)
            XWPFParagraph p1 = doc.getParagraphs().get(1);
            assertFalse(p1.getText().startsWith(" "), "P1 should not start with spaces");
            assertEquals("Dân tộc, tôn giáo:", p1.getText());

            // P[2] was trailing tab -> trailing tab must be stripped
            XWPFParagraph p2 = doc.getParagraphs().get(2);
            assertFalse(p2.getText().endsWith("\t"), "P2 should not end with tab");
            assertTrue(p2.getText().contains("[sinh_ngay_thang_nam]"));

            // 3. Test variable substitution with colon space
            List<TemplateField> fields = List.of(
                    TemplateField.builder()
                            .fieldKey("sinh_ngay_thang_nam")
                            .label("Sinh ngày, tháng, năm")
                            .dataType(TemplateFieldDataType.DATE)
                            .build()
            );
            Map<String, Object> data = Map.of("sinh_ngay_thang_nam", "2026-10-21");

            DocxGenerator.applyFieldsToDoc(doc, fields, data, null);

            // Must have space after colon: "Sinh ngày, tháng, năm: 2026-10-21"
            assertEquals("Sinh ngày, tháng, năm: 2026-10-21", p2.getText());

            // 4. Test cleanDocumentParagraphWhitespace on arbitrary docx with tabs/spaces
            XWPFParagraph dirtyP = doc.createParagraph();
            dirtyP.createRun().setText("\t\tHọ và tên: Nguyễn Văn B   \t");
            DocxGenerator.cleanDocumentParagraphWhitespace(doc);
            assertEquals("Họ và tên: Nguyễn Văn B", dirtyP.getText());
        }
    }

    @Test
    public void testFontColorHighlightAndFormFillFormatting() throws Exception {
        String html = "<div class=\"docx-preview\">"
                + "<p><font face=\"Arial\" color=\"#DC2626\">Văn bản màu đỏ phông Arial</font></p>"
                + "<p><span style=\"color: rgb(33, 64, 154); background-color: rgb(254, 240, 138); font-family: Calibri;\">Văn bản RGB xanh nền vàng phông Calibri</span></p>"
                + "<p><mark>Văn bản dạ quang mark</mark></p>"
                + "<p>Xin chào: <span style=\"color: #DC2626; font-family: Arial; font-weight: bold;\"><span class=\"template-variable-badge\" data-field-id=\"f1\" data-field-key=\"ten_nguoi_nhan\">[ten_nguoi_nhan]</span></span>!</p>"
                + "</div>";

        try (XWPFDocument doc = new XWPFDocument()) {
            DocxGenerator.syncHtmlToDocx(doc, html);

            assertEquals(4, doc.getParagraphs().size());

            // 1. Check Arial + red font
            XWPFParagraph p0 = doc.getParagraphs().get(0);
            assertEquals("Văn bản màu đỏ phông Arial", p0.getText());
            XWPFRun r0 = p0.getRuns().get(0);
            assertEquals("Arial", r0.getFontFamily());
            assertEquals("DC2626", r0.getColor());

            // 2. Check RGB color + highlight + Calibri
            XWPFParagraph p1 = doc.getParagraphs().get(1);
            assertEquals("Văn bản RGB xanh nền vàng phông Calibri", p1.getText());
            XWPFRun r1 = p1.getRuns().get(0);
            assertEquals("Calibri", r1.getFontFamily());
            assertEquals("21409A", r1.getColor());
            assertEquals("yellow", r1.getTextHighlightColor().toString().toLowerCase());

            // 3. Check mark highlight
            XWPFParagraph p2 = doc.getParagraphs().get(2);
            assertEquals("Văn bản dạ quang mark", p2.getText());
            XWPFRun r2 = p2.getRuns().get(0);
            assertEquals("yellow", r2.getTextHighlightColor().toString().toLowerCase());

            // 4. Form fill preserving format
            XWPFParagraph p3 = doc.getParagraphs().get(3);
            assertTrue(p3.getText().contains("[ten_nguoi_nhan]"));

            List<TemplateField> fields = List.of(
                    TemplateField.builder()
                            .fieldKey("ten_nguoi_nhan")
                            .label("Tên người nhận")
                            .dataType(TemplateFieldDataType.TEXT)
                            .build()
            );
            Map<String, Object> data = Map.of("ten_nguoi_nhan", "TS. Trần Văn B");

            DocxGenerator.applyFieldsToDoc(doc, fields, data, null);
            assertEquals("Xin chào: TS. Trần Văn B!", p3.getText());

            // Find the run with TS. Trần Văn B and check formatting
            boolean foundRun = false;
            for (XWPFRun r : p3.getRuns()) {
                if (r.text().contains("TS. Trần Văn B")) {
                    assertEquals("Arial", r.getFontFamily());
                    assertEquals("DC2626", r.getColor());
                    assertTrue(r.isBold());
                    foundRun = true;
                    break;
                }
            }
            assertTrue(foundRun, "Replaced run must preserve original placeholder formatting");
        }
    }

    @Test
    public void testApplyMultiRowTablesToDoc() throws Exception {
        String html = "<div class=\"docx-preview\">"
                + "<table class=\"docx-table\" style=\"border-collapse: collapse; width: 100%;\">"
                + "<tr>"
                + "<th>Tiêu đề 1</th><th>Tiêu đề 2</th><th>Tiêu đề 3</th>"
                + "</tr>"
                + "<tr>"
                + "<td><span class=\"template-variable-badge\" data-field-id=\"c1\" data-field-key=\"cot_1_1\">[cot_1_1]</span></td>"
                + "<td><span class=\"template-variable-badge\" data-field-id=\"c2\" data-field-key=\"cot_1_2\">[cot_1_2]</span></td>"
                + "<td><span class=\"template-variable-badge\" data-field-id=\"c3\" data-field-key=\"cot_1_3\">[cot_1_3]</span></td>"
                + "</tr>"
                + "</table>"
                + "</div>";

        try (XWPFDocument doc = new XWPFDocument()) {
            DocxGenerator.syncHtmlToDocx(doc, html);

            assertEquals(1, doc.getTables().size());
            XWPFTable table = doc.getTables().get(0);
            assertEquals(2, table.getRows().size());

            List<TemplateField> fields = List.of(
                    TemplateField.builder().fieldKey("cot_1_1").label("Cột 1.1").tableIndex(0).tableRowIndex(1).dataType(TemplateFieldDataType.TEXT).build(),
                    TemplateField.builder().fieldKey("cot_1_2").label("Cột 1.2").tableIndex(0).tableRowIndex(1).dataType(TemplateFieldDataType.TEXT).build(),
                    TemplateField.builder().fieldKey("cot_1_3").label("Cột 1.3").tableIndex(0).tableRowIndex(1).dataType(TemplateFieldDataType.TEXT).build()
            );

            // 3 rows of data simulating Excel import
            List<Map<String, Object>> multiRows = List.of(
                    Map.of("cot_1_1", "Hàng 1 Cột 1", "cot_1_2", "Hàng 1 Cột 2", "cot_1_3", "Hàng 1 Cột 3"),
                    Map.of("cot_1_1", "Hàng 2 Cột 1", "cot_1_2", "Hàng 2 Cột 2", "cot_1_3", "Hàng 2 Cột 3"),
                    Map.of("cot_1_1", "Hàng 3 Cột 1", "cot_1_2", "Hàng 3 Cột 2", "cot_1_3", "Hàng 3 Cột 3")
            );

            Map<String, Object> data = new HashMap<>();
            data.put("bang_1", multiRows);

            DocxGenerator.applyFieldsToDoc(doc, fields, data, null);

            // Table should now have 1 header row + 3 data rows = 4 rows!
            assertEquals(4, table.getRows().size());
            assertEquals("Tiêu đề 1", table.getRow(0).getCell(0).getText());
            assertEquals("Hàng 1 Cột 1", table.getRow(1).getCell(0).getText());
            assertEquals("Hàng 1 Cột 2", table.getRow(1).getCell(1).getText());
            assertEquals("Hàng 2 Cột 1", table.getRow(2).getCell(0).getText());
            assertEquals("Hàng 3 Cột 3", table.getRow(3).getCell(2).getText());
        }
    }

    @Test
    public void testTableCaptionBarStrippedAndFullBordersEnforced() throws Exception {
        try (XWPFDocument doc = new XWPFDocument()) {
            String html = "<div>" +
                    "<p>Đầu đoạn văn</p>" +
                    "<div class=\"docx-table-container\" data-user-table=\"1\">" +
                    "  <div class=\"table-caption-bar flex items-center justify-between\">" +
                    "    <span>Bảng 1 (5 cột × 3 dòng)</span>" +
                    "    <span>Bấm vào đây để lọc danh sách biến</span>" +
                    "  </div>" +
                    "  <table class=\"docx-table custom-user-table\">" +
                    "    <thead><tr><th>Cột A</th><th>Cột B</th></tr></thead>" +
                    "    <tbody><tr><td>Dữ liệu A</td><td>Dữ liệu B</td></tr></tbody>" +
                    "  </table>" +
                    "</div>" +
                    "<p>Cuối đoạn văn</p>" +
                    "</div>";

            DocxGenerator.syncHtmlToDocx(doc, html);

            // 1. Verify "Bấm vào đây để lọc danh sách biến" is NOT anywhere in document paragraphs!
            for (XWPFParagraph p : doc.getParagraphs()) {
                String text = p.getText();
                assertFalse(text.contains("Bấm vào đây để lọc danh sách biến"), "Should not contain caption bar button text");
                assertFalse(text.contains("Bảng 1 (5 cột × 3 dòng)"), "Should not contain table caption label");
            }

            // 2. Verify table exists with full borders
            assertEquals(1, doc.getTables().size());
            XWPFTable table = doc.getTables().get(0);
            org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblBorders borders =
                    table.getCTTbl().getTblPr().getTblBorders();
            assertNotNull(borders);
            assertEquals(org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.SINGLE, borders.getTop().getVal());
            assertEquals(org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.SINGLE, borders.getBottom().getVal());
            assertEquals(org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.SINGLE, borders.getLeft().getVal());
            assertEquals(org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.SINGLE, borders.getRight().getVal());
            assertEquals(org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.SINGLE, borders.getInsideH().getVal());
            assertEquals(org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.SINGLE, borders.getInsideV().getVal());

            // 3. Verify font Times New Roman and font size 13 in cells
            XWPFTableCell cell = table.getRow(1).getCell(0);
            assertEquals("Dữ liệu A", cell.getText());
            assertFalse(cell.getParagraphs().isEmpty());
            assertFalse(cell.getParagraphs().get(0).getRuns().isEmpty());
            XWPFRun run = cell.getParagraphs().get(0).getRuns().get(0);
            assertEquals("Times New Roman", run.getFontFamily());
            assertEquals(13.0, run.getFontSizeAsDouble());
        }
    }

    @Test
    public void testFindNguoiBaoCaoThanhTich() throws Exception {
        java.io.File dir = new java.io.File("D:/KLTN");
        java.util.List<java.io.File> files = new java.util.ArrayList<>();
        findDocxFiles(dir, files);
        System.out.println("Found total docx files: " + files.size());
        for (java.io.File file : files) {
            try (java.io.FileInputStream fis = new java.io.FileInputStream(file);
                 XWPFDocument doc = new XWPFDocument(fis)) {
                for (int pi = 0; pi < doc.getParagraphs().size(); pi++) {
                    XWPFParagraph p = doc.getParagraphs().get(pi);
                    String text = p.getText();
                    if (text.contains("\u0110\u01A0N V\u1ECA") || text.contains("TH\u00C0NH T\u00CDCH") || text.contains("B\u00C1O C\u00C1O")) {
                        System.out.println("\n[FILE: " + file.getPath() + "] P " + pi + " style=" + p.getStyle() + ": '" + text + "'");
                        for (int ri = 0; ri < p.getRuns().size(); ri++) {
                            XWPFRun r = p.getRuns().get(ri);
                            System.out.println("  R " + ri + ": isBold=" + r.isBold() + " text='" + r.text() + "' rPr=" + (r.getCTR().isSetRPr() ? r.getCTR().getRPr().xmlText() : "null"));
                        }
                    }
                }
                for (int ti = 0; ti < doc.getTables().size(); ti++) {
                    XWPFTable t = doc.getTables().get(ti);
                    for (int ri = 0; ri < t.getRows().size(); ri++) {
                        for (int ci = 0; ci < t.getRow(ri).getTableCells().size(); ci++) {
                            XWPFTableCell c = t.getRow(ri).getCell(ci);
                            String text = c.getText();
                            if (text.contains("\u0110\u01A0N V\u1ECA") || text.contains("TH\u00C0NH T\u00CDCH") || text.contains("B\u00C1O C\u00C1O")) {
                                System.out.println("\n[FILE: " + file.getPath() + "] Table " + ti + " Cell [" + ri + "," + ci + "]: '" + text + "'");
                                for (XWPFParagraph cp : c.getParagraphs()) {
                                    System.out.println("  CP (style=" + cp.getStyle() + ", pPr=" + (cp.getCTP().isSetPPr() ? cp.getCTP().getPPr().xmlText() : "null") + ")");
                                    for (int cri = 0; cri < cp.getRuns().size(); cri++) {
                                        XWPFRun cr = cp.getRuns().get(cri);
                                        System.out.println("    CR " + cri + ": isBold=" + cr.isBold() + " text='" + cr.text() + "' rPr=" + (cr.getCTR().isSetRPr() ? cr.getCTR().getRPr().xmlText() : "null"));
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
    }

    private void findDocxFiles(java.io.File dir, java.util.List<java.io.File> list) {
        if (dir == null || !dir.exists()) return;
        java.io.File[] files = dir.listFiles();
        if (files == null) return;
        for (java.io.File f : files) {
            if (f.isDirectory()) findDocxFiles(f, list);
            else if (f.getName().endsWith(".docx")) list.add(f);
        }
    }
}
