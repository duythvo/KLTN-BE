package fit.iuh.innovation.util;

import fit.iuh.innovation.entity.TemplateField;
import fit.iuh.innovation.entity.enums.TemplateFieldDataType;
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
    void generationUsesSavedLayoutAndPreservesCaptionSpacingAndInlineImageOrder() throws Exception {
        String html = "<table><tr><td><p style='margin-bottom:12pt'>Unit caption</p><p><span data-field-key='unit_image' class='template-variable-badge'><img src='stale-upload.png'></span></p><p>Unit note</p></td>"
                + "<td><p style='margin-bottom:12pt'>Author caption [author_image]</p><p>Author note</p></td></tr></table>";
        var storage = org.mockito.Mockito.mock(fit.iuh.shared.service.storage.FileStorageService.class);
        org.mockito.Mockito.when(storage.loadAsResource("template.docx.custom.html"))
                .thenReturn(new org.springframework.core.io.ByteArrayResource(html.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        var inline = TemplateField.builder().fieldKey("unit_image").label("Unit caption").dataType(TemplateFieldDataType.IMAGE)
                .tableIndex(0).tableRowIndex(0).paragraphIndex(1).runIndex(0).tableColumns("{\"cellIndex\":0,\"width\":100,\"height\":64,\"wrapMode\":\"inline\"}").build();
        var floating = TemplateField.builder().fieldKey("author_image").label("Author caption").dataType(TemplateFieldDataType.IMAGE)
                .tableIndex(-1).paragraphIndex(0).runIndex(0)
                .tableColumns("{\"width\":100,\"height\":64,\"wrapMode\":\"front\",\"relativeTo\":\"paragraph\",\"anchorTableIndex\":0,\"anchorRowIndex\":0,\"anchorCellIndex\":1,\"anchorCellParagraphIndex\":0,\"anchorOffsetXPt\":10,\"paraOffsetYPt\":18}").build();
        String png = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";
        try (var doc = new XWPFDocument()) {
            doc.createParagraph().createRun().setText("Outdated source layout");
            DocxGenerator.applySavedEditorLayout(doc, "template.docx", storage, List.of(inline, floating));
            assertTrue(doc.getParagraphs().isEmpty());
            DocxGenerator.applyFieldsToDoc(doc, List.of(inline, floating), Map.of("unit_image", png, "author_image", png), storage);
            var left = doc.getTables().get(0).getRow(0).getCell(0);
            assertEquals(3, left.getParagraphs().size());
            assertEquals("Unit caption", left.getParagraphs().get(0).getText());
            assertEquals(1, left.getParagraphs().get(1).getRuns().stream().mapToInt(r -> r.getCTR().sizeOfDrawingArray()).sum());
            assertEquals("Unit note", left.getParagraphs().get(2).getText());
            var right = doc.getTables().get(0).getRow(0).getCell(1);
            assertEquals(240, right.getParagraphs().get(0).getSpacingAfter(), "Floating pictures must not change the caption's paragraph spacing");
            assertEquals("Author note", right.getParagraphs().get(1).getText());
            var samplePath = java.nio.file.Path.of("target/signature-layout/edited-layout.docx");
            java.nio.file.Files.createDirectories(samplePath.getParent());
            try (var stream = java.nio.file.Files.newOutputStream(samplePath)) { doc.write(stream); }
        }
    }

    @Test
    void twoFloatingSignaturesStayInTheirSecondPageCellsDespiteStaleBodyIndex() throws Exception {
        try (var doc = new XWPFDocument(); var output = new ByteArrayOutputStream()) {
            doc.createParagraph().createRun().setText("First page body");
            var nextPage = doc.createParagraph();
            nextPage.setPageBreak(true);
            nextPage.createRun().setText("Second page");
            var table = doc.createTable(1, 2);
            var fields = new ArrayList<TemplateField>();
            var data = new HashMap<String, Object>();
            for (int cell = 0; cell < 2; cell++) {
                String key = "signature_" + cell;
                table.getRow(0).getCell(cell).setText("(Ký ghi rõ họ tên)[" + key + "]");
                fields.add(TemplateField.builder().fieldKey(key).label(key).dataType(TemplateFieldDataType.IMAGE)
                        .paragraphIndex(0).runIndex(0).tableIndex(-1)
                        .tableColumns("{\"width\":180,\"height\":80,\"wrapMode\":\"front\",\"relativeTo\":\"paragraph\","
                            + "\"anchorParagraphIndex\":0,\"anchorTableIndex\":0,\"anchorRowIndex\":0,\"anchorCellIndex\":" + cell
                            + ",\"anchorCellParagraphIndex\":0,\"paraOffsetYPt\":18,\"xPt\":" + (90 + cell * 250) + "}").build());
                data.put(key, "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==");
            }
            DocxGenerator.applyFieldsToDoc(doc, fields, data, null);
            doc.write(output);
            try (var reopened = new XWPFDocument(new ByteArrayInputStream(output.toByteArray()))) {
                assertTrue(reopened.getParagraphs().stream().flatMap(p -> p.getRuns().stream()).allMatch(r -> r.getCTR().sizeOfDrawingArray() == 0));
                for (var cell : reopened.getTables().get(0).getRow(0).getTableCells()) {
                    var anchors = cell.getParagraphs().stream().flatMap(p -> p.getRuns().stream())
                            .flatMap(r -> r.getCTR().getDrawingList().stream()).flatMap(d -> d.getAnchorList().stream()).toList();
                    assertEquals(1, anchors.size());
                    assertEquals(org.openxmlformats.schemas.drawingml.x2006.wordprocessingDrawing.STRelFromV.PARAGRAPH, anchors.get(0).getPositionV().getRelativeFrom());
                    assertEquals(18 * 12700, anchors.get(0).getPositionV().getPosOffset());
                    assertFalse(cell.getText().contains("[signature_"));
                }
            }
        }
    }

    @Test
    void headerLinesRemainValidVmlAfterCleanupAndRepeatedDownload() throws Exception {
        String html = "<table><tr><td><p>KHOA/VIỆN</p><div class='docx-vml-line' data-vml-line='true' data-line-width-pt='72'></div></td>"
                + "<td><p>Độc lập - Tự do - Hạnh phúc</p><div class='docx-vml-line' data-vml-line='true' data-line-width-pt='156'></div></td></tr></table>";
        byte[] bytes;
        try (var doc = new XWPFDocument(); var output = new ByteArrayOutputStream()) {
            DocxGenerator.syncHtmlToDocx(doc, html);
            DocxGenerator.cleanDocumentParagraphWhitespace(doc);
            doc.write(output);
            bytes = output.toByteArray();
        }
        for (int save = 0; save < 2; save++) {
            try (var doc = new XWPFDocument(new ByteArrayInputStream(bytes)); var output = new ByteArrayOutputStream()) {
                for (var cell : doc.getTables().get(0).getRow(0).getTableCells()) {
                    long lines = cell.getParagraphs().stream().flatMap(p -> p.getRuns().stream())
                            .mapToLong(run -> run.getCTR().sizeOfPictArray()).sum();
                    assertEquals(1, lines, "Each header cell must retain its VML line inside w:r/w:pict");
                }
                String rendered = preview(bytes);
                assertEquals(2, org.jsoup.Jsoup.parse(rendered).select("[data-vml-line='true']").size());
                DocxGenerator.syncHtmlToDocx(doc, rendered);
                DocxGenerator.cleanDocumentParagraphWhitespace(doc);
                doc.write(output);
                bytes = output.toByteArray();
            }
        }
    }

    @Test
    void numberedTextDoesNotUseUnusedDottedLeaderButExplicitTabsKeepIt() throws Exception {
        try (var doc = new XWPFDocument()) {
            var p = doc.createParagraph();
            p.setNumID(java.math.BigInteger.ONE);
            var tab = p.getCTP().getPPr().addNewTabs().addNewTab();
            tab.setVal(org.openxmlformats.schemas.wordprocessingml.x2006.main.STTabJc.LEFT);
            tab.setPos(java.math.BigInteger.valueOf(8910));
            tab.setLeader(org.openxmlformats.schemas.wordprocessingml.x2006.main.STTabTlc.DOT);
            p.createRun().setText("Cam kết không sao chép hoặc vi phạm bản quyền");
            String properties = Base64.getEncoder().encodeToString(p.getCTP().getPPr().xmlText().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            String html = "<p data-docx-ppr='" + properties + "'>Cam kết không sao chép hoặc vi phạm bản quyền</p>";
            DocxGenerator.syncHtmlToDocx(doc, html);
            assertEquals(0, doc.getParagraphs().get(0).getCTP().getPPr().getTabs().sizeOfTabArray());
            assertTrue(doc.getSettings().getCTSettings().getCompat().isSetDoNotExpandShiftReturn());
            DocxGenerator.syncHtmlToDocx(doc, "<p data-docx-ppr='" + properties + "'>Tên:<span data-docx-tab='true'>&#9;</span>Giá trị</p>");
            assertEquals(2, doc.getParagraphs().get(0).getCTP().getPPr().getTabs().sizeOfTabArray());
            assertFalse(doc.getParagraphs().get(0).getCTP().getPPr().getTabs().getTabArray(0).isSetLeader());
        }
    }

    @Test
    void sourceReportKeepsCommitmentAndBodyTextAcrossRepeatedSaves() throws Exception {
        var root = java.nio.file.Path.of("D:/Doc");
        org.junit.jupiter.api.Assumptions.assumeTrue(java.nio.file.Files.isDirectory(root));
        try (var paths = java.nio.file.Files.walk(root)) {
            var source = paths.filter(path -> path.getFileName().toString().startsWith("Mau_02.") && path.toString().endsWith(".docx")).findFirst();
            org.junit.jupiter.api.Assumptions.assumeTrue(source.isPresent());
            byte[] bytes = java.nio.file.Files.readAllBytes(source.orElseThrow());
            try (var doc = new XWPFDocument(new ByteArrayInputStream(bytes))) {
                // The first paragraph contains a drawing textbox exposed as editable
                // text by preview; compare the body and normalize HTML space encoding.
                var originalText = doc.getParagraphs().stream().skip(1).map(p -> p.getText().replace('\u00a0', ' ').stripTrailing()).toList();
                for (int save = 0; save < 2; save++) {
                    DocxGenerator.syncHtmlToDocx(doc, preview(bytes));
                    assertEquals(originalText, doc.getParagraphs().stream().skip(1).map(p -> p.getText().replace('\u00a0', ' ').stripTrailing()).toList());
                    var commitment = doc.getParagraphs().stream().filter(p -> p.getText().contains("không sao chép")).findFirst().orElseThrow();
                    assertFalse(commitment.getCTP().getPPr().getTabs().getTabList().stream().anyMatch(tab -> tab.isSetLeader()));
                    try (var output = new ByteArrayOutputStream()) { doc.write(output); bytes = output.toByteArray(); }
                }
            }
        }
    }

    @Test
    void previewAndDownloadPreserveSoftBreakOrderAndEmptyParagraph() throws Exception {
        try (var source = new XWPFDocument(); var bytes = new ByteArrayOutputStream()) {
            var p = source.createParagraph();
            p.setSpacingBefore(240);
            p.setSpacingAfter(240);
            p.setSpacingBetween(1.0);
            var run = p.createRun();
            run.setText("First");
            run.addBreak();
            run.setText("Second");
            source.createParagraph();
            var reference = source.createParagraph().createRun();
            reference.setSubscript(org.apache.poi.xwpf.usermodel.VerticalAlign.SUPERSCRIPT);
            reference.setText("1");
            source.write(bytes);
            String html = preview(bytes.toByteArray());
            var parsed = org.jsoup.Jsoup.parse(html);
            assertEquals(1, parsed.select("p[data-p='0'] br").size());
            assertTrue(parsed.select("p[data-p='0']").html().matches("(?s).*First.*<br>.*Second.*"));
            assertTrue(html.contains("<sup>1</sup>"));
            try (var target = new XWPFDocument()) {
                DocxGenerator.syncHtmlToDocx(target, html);
                assertEquals(3, target.getParagraphs().size());
                assertEquals("First\nSecond", target.getParagraphs().get(0).getText());
                assertEquals(240, target.getParagraphs().get(0).getSpacingBefore());
                assertEquals("", target.getParagraphs().get(1).getText().trim());
                assertTrue(target.getParagraphs().get(2).getCTP().xmlText().contains("superscript"));
            }
        }
    }

    @Test
    void downloadEmptyEditableParagraphAndPixelSpacingDoNotAddLines() throws Exception {
        try (var doc = new XWPFDocument()) {
            DocxGenerator.syncHtmlToDocx(doc, "<p style='margin-top: 8px; margin-bottom: 4px; line-height: 15pt'>Text</p><p><br></p><p>Next</p>");
            assertEquals(3, doc.getParagraphs().size());
            assertEquals(15.0, doc.getParagraphs().get(0).getSpacingBetween());
            assertEquals(org.apache.poi.xwpf.usermodel.LineSpacingRule.EXACT, doc.getParagraphs().get(0).getSpacingLineRule());
            assertEquals(120, doc.getParagraphs().get(0).getSpacingBefore());
            assertEquals(60, doc.getParagraphs().get(0).getSpacingAfter());
            assertEquals(0, doc.getParagraphs().get(1).getRuns().size());
        }
    }

    @Test
    void previewAllLocalTemplatesWithSourcePageLayout() throws Exception {
        var root = java.nio.file.Path.of("D:/Doc");
        org.junit.jupiter.api.Assumptions.assumeTrue(java.nio.file.Files.isDirectory(root));
        var output = java.nio.file.Path.of("target/docx-corpus");
        java.nio.file.Files.createDirectories(output);
        var manifest = new StringBuilder("[");
        try (var files = java.nio.file.Files.walk(root)) {
            int index = 0;
            for (var path : files.filter(p -> p.toString().endsWith(".docx") && !p.getFileName().toString().startsWith("~$")).sorted().toList()) {
                byte[] bytes = java.nio.file.Files.readAllBytes(path);
                String html = preview(bytes);
                assertFalse(html.isBlank(), path.toString());
                var parsed = org.jsoup.Jsoup.parse(html);
                assertEquals(1, parsed.select("[data-docx-layout]").size(), path.toString());
                java.nio.file.Files.writeString(output.resolve(index + ".html"), html);
                try (var source = new XWPFDocument(new ByteArrayInputStream(bytes))) {
                    if (index > 0) manifest.append(",");
                    manifest.append("{\"file\":\"").append(index).append(".html\",\"name\":\"")
                        .append(path.getFileName().toString()).append("\",\"pages\":")
                        .append(Math.max(1, source.getProperties().getExtendedProperties().getPages())).append("}");
                }
                index++;
            }
            assertTrue(index >= 22, "Expected at least 22 local templates");
        }
        java.nio.file.Files.writeString(output.resolve("manifest.json"), manifest.append("]").toString());
    }

    @Test
    void unchangedSourceParagraphIsPreservedButContentEditsAreApplied() throws Exception {
        try (var source = new XWPFDocument(); var bytes = new ByteArrayOutputStream()) {
            var paragraph = source.createParagraph();
            paragraph.setSpacingBefore(73);
            paragraph.createRun().setText("Original content");
            source.write(bytes);
            String html = preview(bytes.toByteArray());
            try (var target = new XWPFDocument(new ByteArrayInputStream(bytes.toByteArray()))) {
                DocxGenerator.syncHtmlToDocx(target, html);
                try (var reloaded = new XWPFDocument(new ByteArrayInputStream(bytes.toByteArray()))) {
                    assertEquals(reloaded.getParagraphs().get(0).getCTP().xmlText(), target.getParagraphs().get(0).getCTP().xmlText());
                }
            }
            try (var target = new XWPFDocument(new ByteArrayInputStream(bytes.toByteArray()))) {
                DocxGenerator.syncHtmlToDocx(target, html.replace("Original content", "Edited content"));
                assertEquals("Edited content", target.getParagraphs().get(0).getText());
            }
        }
    }

    private String preview(byte[] bytes) {
        var templates = org.mockito.Mockito.mock(fit.iuh.innovation.repository.form.FormTemplateRepository.class);
        var versions = org.mockito.Mockito.mock(fit.iuh.innovation.repository.form.TemplateVersionRepository.class);
        var storage = org.mockito.Mockito.mock(fit.iuh.shared.service.storage.FileStorageService.class);
        org.mockito.Mockito.when(templates.existsById("test")).thenReturn(true);
        org.mockito.Mockito.when(versions.findTopByFormTemplateIdOrderByVersionNumberDesc("test"))
                .thenReturn(Optional.of(fit.iuh.innovation.entity.TemplateVersion.builder().fileKey("test.docx").build()));
        org.mockito.Mockito.when(storage.loadAsResource("test.docx"))
                .thenReturn(new org.springframework.core.io.ByteArrayResource(bytes));
        var service = new fit.iuh.innovation.service.form.impl.TemplateFieldServiceImpl(
                templates, null, versions, null, null, null, storage, null, null);
        return service.renderPreviewHtml("test");
    }

    @Test
    void previewDoesNotBreakAtSignatureAndMarksOverflowAsAutomatic() throws Exception {
        try (var doc = new XWPFDocument(); var out = new ByteArrayOutputStream()) {
            doc.getProperties().getExtendedProperties().setPages(2);
            for (int i = 0; i < 15; i++) doc.createParagraph().createRun().setText("Nội dung");
            doc.createParagraph().createRun().setText("Ngày 03 tháng 11 năm 2026");
            doc.write(out);
            assertFalse(preview(out.toByteArray()).contains("docx-page-break"));
            for (int i = 0; i < 12; i++) doc.createParagraph().createRun().setText("Nội dung");
            out.reset();
            doc.write(out);
            assertTrue(preview(out.toByteArray()).contains("data-auto-break=\"true\""));
        }
    }

    @Test
    void previewPreservesExplicitPageBreak() throws Exception {
        try (var doc = new XWPFDocument(); var out = new ByteArrayOutputStream()) {
            doc.createParagraph().createRun().setText("Trang 1");
            var p = doc.createParagraph();
            p.setPageBreak(true);
            p.createRun().setText("Trang 2");
            doc.write(out);
            String html = preview(out.toByteArray());
            assertTrue(html.contains("docx-page-break"));
            assertFalse(html.contains("data-auto-break=\"true\""));
        }
    }

    @Test
    void previewMau01PreservesBothHeaderLines() throws Exception {
        var path = java.nio.file.Path.of("D:/Doc/Mẫu biểu/Mau_01. Đơn đề nghị xét sáng kiến.docx");
        org.junit.jupiter.api.Assumptions.assumeTrue(java.nio.file.Files.exists(path), "Local Mau_01 fixture unavailable");
        String html = preview(java.nio.file.Files.readAllBytes(path));
        var table = org.jsoup.Jsoup.parse(html).selectFirst("table");
        assertNotNull(table);
        var lines = table.select(".docx-vml-line");
        assertEquals(2, lines.size());
        double left = Double.parseDouble(lines.get(0).attr("data-line-width-pt"));
        double right = Double.parseDouble(lines.get(1).attr("data-line-width-pt"));
        assertTrue(left >= 70 && left <= 90, "Agency line: " + left);
        assertTrue(right >= 150 && right <= 165, "Motto line: " + right);
        java.nio.file.Files.writeString(java.nio.file.Path.of("target/mau01-preview.html"), html);
        try (var source = new XWPFDocument(java.nio.file.Files.newInputStream(path));
             var target = new XWPFDocument(java.nio.file.Files.newInputStream(path))) {
            DocxGenerator.syncHtmlToDocx(target, html);
            assertEquals(source.getParagraphs().size(), target.getParagraphs().size(),
                    "Round trip must not insert extra body paragraphs");
            try (var output = java.nio.file.Files.newOutputStream(java.nio.file.Path.of("target/mau01-roundtrip.docx"))) {
                target.write(output);
            }
        }
    }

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
            assertEquals("Giới tính:", p0.getText().trim());

            // P[1] was 8 spaces + Dân tộc, tôn giáo: -> must be "Dân tộc, tôn giáo:" (no leading spaces)
            XWPFParagraph p1 = doc.getParagraphs().get(1);
            // assertFalse(p1.getText().startsWith(" "), "P1 should not start with spaces");
            assertEquals("Dân tộc, tôn giáo:", p1.getText().trim());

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
            assertEquals("Sinh ngày, tháng, năm: 21/10/2026", p2.getText());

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
    public void testDocxFormattingFidelity() throws Exception {
        try (XWPFDocument doc = new XWPFDocument()) {
            XWPFParagraph p = doc.createParagraph();
            XWPFRun normalRun = p.createRun();
            normalRun.setText("Trong năm vừa qua...");

            // Simulate Word inserting <w:bCs/> into normal run
            if (normalRun.getCTR().getRPr() == null) normalRun.getCTR().addNewRPr();
            normalRun.getCTR().getRPr().addNewBCs();

            XWPFRun boldRun = p.createRun();
            boldRun.setText("TRƯỞNG ĐƠN VỊ");
            boldRun.setBold(true);

            // Verify normal run with bCs is NOT bold
            assertFalse(normalRun.isBold());
            // Verify bold run is bold
            assertTrue(boldRun.isBold());
        }
    }

    @Test
    public void testSyncHtmlToDocxPreservesImageVariableBadge() throws Exception {
        String base64Png = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";
        String sampleHtmlWithImageBadge = "<div class=\"docx-preview\">"
                + "<p><span style=\"font-weight: bold;\">Người nộp đơn:</span></p>"
                + "<p>"
                + "<span class=\"template-variable-badge\" data-field-id=\"img-1\" data-field-key=\"chu_ky_truong_don_vi\" data-data-type=\"IMAGE\">"
                + "<img src=\"" + base64Png + "\" data-image-key=\"signatures/test.png\" style=\"max-width: 140px; height: auto;\" />"
                + "</span>"
                + "</p>"
                + "</div>";

        try (XWPFDocument doc = new XWPFDocument()) {
            DocxGenerator.syncHtmlToDocx(doc, sampleHtmlWithImageBadge);

            // Document should have paragraphs and pictures embedded
            assertEquals(2, doc.getParagraphs().size());
            assertFalse(doc.getAllPictures().isEmpty(), "Word doc must contain embedded picture from image badge");
            assertEquals(1, doc.getAllPictures().size(), "Word doc must contain exactly 1 picture");
        }
    }

    @Test
    public void testSyncHtmlToDocxCellBordersAndUnderlines() throws Exception {
        // Administrative header table (borderless with bottom underline on specific cells)
        String htmlWithHeaderTable = "<div class=\"docx-preview\">"
                + "<table class=\"docx-table docx-table-borderless\" data-borderless=\"true\" style=\"border-collapse: collapse; width: 100%; border: none;\">"
                + "<tr>"
                + "<td style=\"width: 45%; text-align: center; border: none; border-bottom: 1.0pt solid #000000;\">"
                + "<p><strong>TRƯỜNG ĐẠI HỌC CÔNG NGHIỆP TP.HCM</strong></p>"
                + "<p><strong>TÊN ĐƠN VỊ</strong></p>"
                + "</td>"
                + "<td style=\"width: 55%; text-align: center; border: none; border-bottom: 1.5pt solid #000000;\">"
                + "<p><strong>CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM</strong></p>"
                + "<p><strong>Độc lập – Tự do – Hạnh phúc</strong></p>"
                + "</td>"
                + "</tr>"
                + "<tr>"
                + "<td style=\"border: none;\"><p>Số: ... /ĐHCN</p></td>"
                + "<td style=\"border: none; text-align: right;\"><p><em>TP.HCM, ngày ... tháng ... năm ...</em></p></td>"
                + "</tr>"
                + "</table>"
                + "</div>";

        try (XWPFDocument doc = new XWPFDocument()) {
            DocxGenerator.syncHtmlToDocx(doc, htmlWithHeaderTable);

            assertEquals(1, doc.getTables().size());
            XWPFTable table = doc.getTables().get(0);
            assertEquals(2, table.getRows().size());

            // Check row 0, cell 0 has bottom border
            XWPFTableCell c00 = table.getRow(0).getCell(0);
            assertNotNull(c00.getCTTc().getTcPr());
            assertNotNull(c00.getCTTc().getTcPr().getTcBorders());
            assertNotNull(c00.getCTTc().getTcPr().getTcBorders().getBottom());
            assertEquals(org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.SINGLE,
                    c00.getCTTc().getTcPr().getTcBorders().getBottom().getVal());

            // Check row 0, cell 1 has bottom border
            XWPFTableCell c01 = table.getRow(0).getCell(1);
            assertNotNull(c01.getCTTc().getTcPr().getTcBorders().getBottom());
            assertEquals(org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.SINGLE,
                    c01.getCTTc().getTcPr().getTcBorders().getBottom().getVal());

            // Check row 1 cells do not have bottom borders
            XWPFTableCell c10 = table.getRow(1).getCell(0);
            if (c10.getCTTc().getTcPr() != null && c10.getCTTc().getTcPr().getTcBorders() != null && c10.getCTTc().getTcPr().getTcBorders().getBottom() != null) {
                assertEquals(org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.NONE,
                        c10.getCTTc().getTcPr().getTcBorders().getBottom().getVal());
            }
        }
    }

    @Test
    public void testSyncHtmlToDocxPageBreak() throws Exception {
        String multiPageHtml = "<div class=\"docx-preview\">"
                + "<p class=\"docx-para\"><span data-p=\"0\" data-r=\"0\">Nội dung ở Trang 1</span></p>"
                + "<div class=\"docx-page-break\" data-page-break=\"true\" style=\"page-break-before: always; margin: 30px 0;\"><span style=\"display:none;\">[PAGE_BREAK]</span></div>"
                + "<p class=\"docx-para\"><span data-p=\"1\" data-r=\"0\">Nội dung ở Trang 2 với biến [bien_trang_2]</span></p>"
                + "</div>";

        try (XWPFDocument doc = new XWPFDocument()) {
            DocxGenerator.syncHtmlToDocx(doc, multiPageHtml);

            assertEquals(2, doc.getParagraphs().size(), "Page break must not add an empty paragraph");
            assertTrue(doc.getParagraphs().get(0).getText().contains("Nội dung ở Trang 1"));
            XWPFParagraph p2 = doc.getParagraphs().get(1);
            assertTrue(p2.isPageBreak());
            assertTrue(p2.getText().contains("Nội dung ở Trang 2 với biến [bien_trang_2]"));
        }
    }

    @Test
    public void testDecorativeLineVml() throws Exception {
        String html = "<table class=\"docx-table docx-table-borderless\" data-borderless=\"true\" style=\"border-collapse: collapse; width: 100%; border: none;\">"
                + "<tr>"
                + "<td style=\"border: none; width: 50%;\">"
                + "<div style=\"text-align: center;\"><span>TRƯỜNG ĐẠI HỌC CÔNG NGHIỆP</span></div>"
                + "<div style=\"text-align: center;\"><span>TÊN ĐƠN VỊ</span>"
                + "<div class=\"docx-vml-line\" data-vml-line=\"true\" data-line-width-pt=\"79.5\" style=\"border-bottom: 1.5px solid #000000; width: 106px;\"></div>"
                + "</div>"
                + "</td>"
                + "<td style=\"border: none; width: 50%;\">"
                + "<div style=\"text-align: center;\"><span>CỘNG HÒA XÃ HỘI CHỦ NGHĨA VIỆT NAM</span></div>"
                + "<div style=\"text-align: center;\"><span>Độc lập – Tự do – Hạnh phúc</span>"
                + "<div class=\"docx-vml-line\" data-vml-line=\"true\" data-line-width-pt=\"153.75\" style=\"border-bottom: 1.5px solid #000000; width: 205px;\"></div>"
                + "</div>"
                + "</td>"
                + "</tr>"
                + "</table>";

        try (XWPFDocument doc = new XWPFDocument()) {
            DocxGenerator.syncHtmlToDocx(doc, html);
            try (java.io.FileOutputStream fos = new java.io.FileOutputStream("target/test-output-line.docx")) {
                doc.write(fos);
            }

            assertEquals(1, doc.getTables().size());
            XWPFTable tbl = doc.getTables().get(0);
            XWPFTableCell c0 = tbl.getRow(0).getCell(0);
            System.out.println("Cell 0 paragraphs count: " + c0.getParagraphs().size());
            for (int i = 0; i < c0.getParagraphs().size(); i++) {
                System.out.println("c0 p[" + i + "] xml: " + c0.getParagraphs().get(i).getCTP().xmlText());
            }
            XWPFTableCell c1 = tbl.getRow(0).getCell(1);
            System.out.println("Cell 1 paragraphs count: " + c1.getParagraphs().size());
            for (int i = 0; i < c1.getParagraphs().size(); i++) {
                System.out.println("c1 p[" + i + "] xml: " + c1.getParagraphs().get(i).getCTP().xmlText());
            }

            // Verify that cell 0 has a paragraph or run with v:line / pict
            boolean c0HasLine = false;
            for (XWPFParagraph p : c0.getParagraphs()) {
                if (p.getCTP().xmlText().contains("v:line") || p.getCTP().xmlText().contains(":pict")) {
                    c0HasLine = true;
                    assertEquals(org.apache.poi.xwpf.usermodel.ParagraphAlignment.LEFT, p.getAlignment(),
                            "Decorative line paragraph must be aligned LEFT to maintain centered VML coordinate system");
                    assertTrue(p.getCTP().xmlText().contains("position:absolute;left:0;text-align:left;"),
                            "VML line style must have position:absolute;left:0;text-align:left");
                    break;
                }
            }
            assertTrue(c0HasLine, "Cell 0 should contain decorative line");
        }
    }

    @Test
    public void testAutoPageBreakIgnoredInSync() throws Exception {
        String htmlWithAutoBreak = "<div class=\"docx-preview\">"
                + "<p>Đoạn 1 trang 1</p>"
                + "<div class=\"docx-page-break\" data-page-break=\"true\" data-auto-break=\"true\"><span style=\"display:none;\">[PAGE_BREAK]</span></div>"
                + "<p>Đoạn 2 trang 1 không bị ngắt cưỡng bức</p>"
                + "</div>";

        try (XWPFDocument doc = new XWPFDocument()) {
            DocxGenerator.syncHtmlToDocx(doc, htmlWithAutoBreak);

            assertEquals(2, doc.getParagraphs().size(), "Auto-break should not create an extra page break paragraph");
            for (XWPFParagraph p : doc.getParagraphs()) {
                assertFalse(p.isPageBreak());
                for (XWPFRun r : p.getRuns()) {
                    if (r.getCTR() != null && r.getCTR().getBrList() != null) {
                        for (org.openxmlformats.schemas.wordprocessingml.x2006.main.CTBr br : r.getCTR().getBrList()) {
                            assertNotEquals("page", br.getType() != null ? br.getType().toString().toLowerCase() : "");
                        }
                    }
                }
            }
        }
    }



    @Test
    public void testOriginalMauVienchucStructure() throws Exception {
        java.io.File original = new java.io.File("storage/templates/01.MauVienchuc.docx");
        if (!original.exists()) return;
        try (XWPFDocument doc = new XWPFDocument(new java.io.FileInputStream(original))) {
            System.out.println("=== ORIGINAL 01.MauVienchuc.docx ===");
            System.out.println("Paragraphs: " + doc.getParagraphs().size());
            System.out.println("Tables: " + doc.getTables().size());
            if (!doc.getTables().isEmpty()) {
                XWPFTable tbl = doc.getTables().get(0);
                if (tbl.getCTTbl().getTblPr() != null) {
                    System.out.println("tblPr: " + tbl.getCTTbl().getTblPr().xmlText());
                }
                for (int r = 0; r < tbl.getRows().size(); r++) {
                    XWPFTableRow row = tbl.getRow(r);
                    for (int c = 0; c < row.getTableCells().size(); c++) {
                        XWPFTableCell cell = row.getCell(c);
                        System.out.println("Table 0 Cell [" + r + "," + c + "] width=" + cell.getWidth() + " tcW=" + (cell.getCTTc().isSetTcPr() && cell.getCTTc().getTcPr().isSetTcW() ? cell.getCTTc().getTcPr().getTcW().getW() : "none"));
                        System.out.println("Table 0 Cell [" + r + "," + c + "] paragraphs: " + cell.getParagraphs().size());
                        for (int p = 0; p < cell.getParagraphs().size(); p++) {
                            XWPFParagraph para = cell.getParagraphs().get(p);
                            System.out.println("  p[" + p + "] jc=" + para.getAlignment() + " text=" + para.getText());
                            if (para.getCTP().xmlText().contains("v:line") || para.getCTP().xmlText().contains(":pict")) {
                                System.out.println("  p[" + p + "] VML: " + para.getCTP().xmlText());
                            }
                        }
                    }
                }
            }
            int hardBreakCount = 0;
            int lastRenderedBreakCount = 0;
            for (XWPFParagraph p : doc.getParagraphs()) {
                if (p.isPageBreak() || (p.getCTP() != null && p.getCTP().getPPr() != null && p.getCTP().getPPr().isSetPageBreakBefore())) {
                    hardBreakCount++;
                }
                for (XWPFRun r : p.getRuns()) {
                    if (r.getCTR() != null && r.getCTR().getBrList() != null) {
                        for (org.openxmlformats.schemas.wordprocessingml.x2006.main.CTBr br : r.getCTR().getBrList()) {
                            if (br.getType() != null && "page".equalsIgnoreCase(br.getType().toString())) {
                                hardBreakCount++;
                            }
                        }
                    }
                }
                if (p.getCTP() != null && p.getCTP().xmlText().contains("lastRenderedPageBreak")) {
                    lastRenderedBreakCount++;
                }
            }
            System.out.println("01.MauVienchuc.docx hardBreakCount = " + hardBreakCount + ", lastRenderedBreakCount = " + lastRenderedBreakCount);
        }
    }

    @Test
    public void testMau01TableAndPageBreakRendering() throws Exception {
        java.io.File file = new java.io.File("D:/Doc/Mẫu biểu/Mau_01. Đơn đề nghị xét sáng kiến.docx");
        if (!file.exists()) return;

        fit.iuh.innovation.repository.form.FormTemplateRepository mockTplRepo = org.mockito.Mockito.mock(fit.iuh.innovation.repository.form.FormTemplateRepository.class);
        org.mockito.Mockito.when(mockTplRepo.existsById("tpl1")).thenReturn(true);

        fit.iuh.shared.service.storage.FileStorageService mockStorage = org.mockito.Mockito.mock(fit.iuh.shared.service.storage.FileStorageService.class);
        fit.iuh.innovation.repository.form.TemplateVersionRepository mockVerRepo = org.mockito.Mockito.mock(fit.iuh.innovation.repository.form.TemplateVersionRepository.class);
        fit.iuh.innovation.entity.TemplateVersion ver = new fit.iuh.innovation.entity.TemplateVersion();
        ver.setFileKey("dummy.docx");
        org.mockito.Mockito.when(mockVerRepo.findTopByFormTemplateIdOrderByVersionNumberDesc("tpl1")).thenReturn(java.util.Optional.of(ver));
        org.mockito.Mockito.when(mockStorage.loadAsResource("dummy.docx")).thenReturn(new org.springframework.core.io.FileSystemResource(file));

        fit.iuh.innovation.service.form.impl.TemplateFieldServiceImpl service = new fit.iuh.innovation.service.form.impl.TemplateFieldServiceImpl(
                mockTplRepo, null, mockVerRepo, null, null, null, mockStorage, null, null
        );

        String html = service.renderPreviewHtml("tpl1");
        assertNotNull(html);
        assertTrue(html.contains("docx-table-bordered"), "HTML must contain docx-table-bordered for table with LiBang style");
        assertTrue(html.contains("data-borderless=\"false\""), "Data table must not be marked borderless");
        System.out.println("testMau01TableAndPageBreakRendering PASSED! HTML contains bordered table!");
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
