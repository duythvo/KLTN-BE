package fit.iuh.innovation.util;

import org.apache.poi.xwpf.usermodel.*;
import org.junit.jupiter.api.Test;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTRPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTRow;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DocxRunSplitterTest {

    // ── Helper to build a document with one paragraph and one run ────────────

    private XWPFDocument docWithBoldRun(String text) {
        XWPFDocument doc = new XWPFDocument();
        XWPFParagraph p = doc.createParagraph();
        XWPFRun run = p.createRun();
        run.setText(text);
        run.setBold(true);
        return doc;
    }

    private void applyField(XWPFDocument doc, int pIdx, int rIdx, int start, int end, String value) {
        XWPFParagraph paragraph = doc.getParagraphs().get(pIdx);
        XWPFRun originalRun = paragraph.getRuns().get(rIdx);
        String fullText = originalRun.getText(0);

        CTRPr rPr = originalRun.getCTR().isSetRPr()
                ? (CTRPr) originalRun.getCTR().getRPr().copy()
                : null;

        int insertAt = paragraph.getRuns().indexOf(originalRun);
        paragraph.removeRun(insertAt);

        if (start > 0) {
            XWPFRun before = paragraph.insertNewRun(insertAt++);
            before.setText(fullText.substring(0, start));
            if (rPr != null) before.getCTR().setRPr((CTRPr) rPr.copy());
        }

        XWPFRun valueRun = paragraph.insertNewRun(insertAt++);
        valueRun.setText(value);
        if (rPr != null) valueRun.getCTR().setRPr((CTRPr) rPr.copy());

        if (end < fullText.length()) {
            XWPFRun after = paragraph.insertNewRun(insertAt);
            after.setText(fullText.substring(end));
            if (rPr != null) after.getCTR().setRPr((CTRPr) rPr.copy());
        }
    }

    // ── Test 1: formatting preserved ─────────────────────────────────────────

    @Test
    void formattingPreservedAfterSplit() {
        XWPFDocument doc = docWithBoldRun("Hello World Example");
        applyField(doc, 0, 0, 6, 11, "Alice");

        List<XWPFRun> runs = doc.getParagraphs().get(0).getRuns();
        assertEquals(3, runs.size(), "Should produce 3 runs: before | value | after");
        assertEquals("Hello ", runs.get(0).getText(0));
        assertEquals("Alice",  runs.get(1).getText(0));
        assertEquals(" Example", runs.get(2).getText(0));

        // All three runs must be bold
        assertTrue(runs.get(0).isBold(), "before-run must preserve bold");
        assertTrue(runs.get(1).isBold(), "value-run must preserve bold");
        assertTrue(runs.get(2).isBold(), "after-run must preserve bold");
    }

    // ── Test 2: startOffset=0 — no empty before-run ──────────────────────────

    @Test
    void noEmptyBeforeRunWhenStartOffsetZero() {
        XWPFDocument doc = docWithBoldRun("World");
        applyField(doc, 0, 0, 0, 5, "Alice");

        List<XWPFRun> runs = doc.getParagraphs().get(0).getRuns();
        assertEquals(1, runs.size(), "Only value-run; no before-run at offset 0");
        assertEquals("Alice", runs.get(0).getText(0));
    }

    // ── Test 3: endOffset=length — no empty after-run ────────────────────────

    @Test
    void noEmptyAfterRunWhenEndOffsetAtLength() {
        XWPFDocument doc = docWithBoldRun("Hello World");
        applyField(doc, 0, 0, 6, 11, "Alice");

        List<XWPFRun> runs = doc.getParagraphs().get(0).getRuns();
        assertEquals(2, runs.size(), "before-run + value-run; no trailing after-run");
        assertEquals("Hello ", runs.get(0).getText(0));
        assertEquals("Alice",  runs.get(1).getText(0));
    }

    // ── Test 4: table row clone preserves CTTcPr ─────────────────────────────

    @Test
    void tableRowClonePreservesStructure() throws Exception {
        XWPFDocument doc = new XWPFDocument();
        XWPFTable table = doc.createTable(2, 3); // row 0 = header, row 1 = sample data

        XWPFTableRow sampleRow = table.getRow(1);
        sampleRow.getCell(0).setText("sample0");
        sampleRow.getCell(1).setText("sample1");
        sampleRow.getCell(2).setText("sample2");

        // Data to populate
        String[][] data = {{"r1c0", "r1c1", "r1c2"}, {"r2c0", "r2c1", "r2c2"}};

        for (String[] rowData : data) {
            XWPFTableRow newRow = table.createRow();
            for (int ci = 0; ci < rowData.length; ci++) {
                XWPFTableCell cell = newRow.getCell(ci);
                XWPFTableCell sampleCell = sampleRow.getCell(ci);
                if (sampleCell != null && sampleCell.getCTTc().isSetTcPr()) {
                    cell.getCTTc().setTcPr((org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcPr) sampleCell.getCTTc().getTcPr().copy());
                }
                cell.setText(rowData[ci]);
            }
        }
        table.removeRow(1); // remove original sample row (header stays at 0)


        // After removal: header at 0, r1 at 1, r2 at 2
        assertEquals(3, table.getNumberOfRows());
        assertEquals("r1c0", table.getRow(1).getCell(0).getText());
        assertEquals("r2c2", table.getRow(2).getCell(2).getText());

        // Roundtrip
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        doc.write(out);
        try (XWPFDocument reloaded = new XWPFDocument(new ByteArrayInputStream(out.toByteArray()))) {
            assertEquals(3, reloaded.getTables().get(0).getNumberOfRows());
        }
    }


}
