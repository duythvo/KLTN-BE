package fit.iuh.shared.util;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.apache.poi.xwpf.usermodel.XWPFAbstractNum;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFNumbering;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.junit.jupiter.api.Test;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTAbstractNum;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTNumbering;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.NumberingDocument;

/**
 * List numbers in the PDF are Word's: xdocreport printed "%4." for a list starting at a deeper
 * level and "1.%2" for a level-2 item without a level-1 parent.
 */
class DocxPdfTest {
    static final String W =
            "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";

    private static String lvl(int ilvl, String fmt, String text) {
        return "<w:lvl w:ilvl=\""
                + ilvl
                + "\"><w:start w:val=\"1\"/><w:numFmt w:val=\""
                + fmt
                + "\"/><w:lvlText w:val=\""
                + text
                + "\"/><w:lvlJc w:val=\"left\"/><w:pPr><w:ind w:left=\""
                + (720 + 360 * ilvl)
                + "\" w:hanging=\"360\"/></w:pPr></w:lvl>";
    }

    private static XWPFDocument document() throws Exception {
        InputStream in = DocxPdfTest.class.getResourceAsStream("/docx-marker/mau01/original.docx");
        XWPFDocument doc = new XWPFDocument(in);
        // remove the sample's content, keep its styles
        while (doc.getBodyElements().size() > 1) doc.removeBodyElement(0);
        XWPFNumbering numbering =
                doc.getNumbering() != null ? doc.getNumbering() : doc.createNumbering();
        CTNumbering multi =
                NumberingDocument.Factory.parse(
                                "<w:numbering "
                                        + W
                                        + "><w:abstractNum w:abstractNumId=\"90\">"
                                        + lvl(0, "decimal", "%1.")
                                        + lvl(1, "decimal", "%1.%2")
                                        + lvl(2, "lowerLetter", "%3)")
                                        + lvl(3, "decimal", "%4.")
                                        + "</w:abstractNum><w:abstractNum w:abstractNumId=\"91\">"
                                        + lvl(0, "upperRoman", "%1.")
                                        + "</w:abstractNum></w:numbering>")
                        .getNumbering();
        for (CTAbstractNum a : multi.getAbstractNumArray())
            numbering.addAbstractNum(new XWPFAbstractNum(a, numbering));
        numbering.addNum(BigInteger.valueOf(90), BigInteger.valueOf(90));
        numbering.addNum(BigInteger.valueOf(91), BigInteger.valueOf(91));
        // a second instance of the roman list that restarts at 1
        numbering.addNum(BigInteger.valueOf(91), BigInteger.valueOf(92));
        var restart = numbering.getNum(BigInteger.valueOf(92)).getCTNum().addNewLvlOverride();
        restart.setIlvl(BigInteger.ZERO);
        restart.addNewStartOverride().setVal(BigInteger.ONE);
        return doc;
    }

    private static void item(XWPFDocument doc, int numId, int level, String text) {
        XWPFParagraph p = doc.createParagraph();
        var numPr = p.getCTP().addNewPPr().addNewNumPr();
        numPr.addNewNumId().setVal(BigInteger.valueOf(numId));
        numPr.addNewIlvl().setVal(BigInteger.valueOf(level));
        p.createRun().setText(text);
    }

    /** Level text of each numbered paragraph after the numbers were computed. */
    private static List<String> labels(XWPFDocument doc) {
        List<String> out = new ArrayList<>();
        for (XWPFParagraph p : doc.getParagraphs()) {
            if (p.getNumID() == null) continue;
            var num = doc.getNumbering().getNum(p.getNumID());
            var abs =
                    doc.getNumbering()
                            .getAbstractNum(num.getCTNum().getAbstractNumId().getVal())
                            .getCTAbstractNum();
            out.add(abs.getLvlArray(p.getNumIlvl().intValue()).getLvlText().getVal());
        }
        return out;
    }

    @Test
    void numbersAreComputedPerLevelAsInWord() throws Exception {
        try (XWPFDocument doc = document();
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            item(doc, 90, 3, "Kê khai (cấp 4 không có cấp trên)"); // "%4."  → 1.
            item(doc, 90, 3, "Ký tên hệ thống"); // → 2.
            item(doc, 90, 1, "Nếu là đảng viên (cấp 2 không có cấp 1)"); // "%1.%2" → 1.1
            item(doc, 90, 0, "Sau khi hoàn tất"); // → 1.
            item(doc, 90, 1, "Tạo phiên họp"); // → 1.1
            item(doc, 90, 2, "Ý kiến"); // → a)
            item(doc, 90, 2, "Đánh giá"); // → b)
            item(doc, 90, 0, "Phiên tiếp theo"); // → 2.
            item(doc, 90, 1, "Đồng ý"); // → 2.1 (level 1 restarted)
            item(doc, 91, 0, "Mục La Mã"); // → I.
            item(doc, 91, 0, "Mục La Mã 2"); // → II.
            item(doc, 92, 0, "Danh sách bắt đầu lại"); // → I. (startOverride)
            DocxPdf.convert(doc, out);
            assertEquals(
                    List.of(
                            "1.", "2.", "1.1", "1.", "1.1", "a)", "b)", "2.", "2.1", "I.", "II.",
                            "I."),
                    labels(doc));
            assertTrue(out.size() > 1000);
            Path pdf = Path.of("target", "docx-pdf-numbering.pdf"); // for a visual check
            Files.createDirectories(pdf.getParent());
            Files.write(pdf, out.toByteArray());
        }
    }

    /**
     * Every sample Word file of the project converts, and no numbered paragraph keeps a "%n"
     * placeholder.
     */
    @Test
    void realTemplatesConvertWithLiteralNumbers() throws Exception {
        List<Path> samples;
        try (var files = Files.walk(Path.of("src/test/resources/docx-marker"))) {
            samples = files.filter(f -> f.toString().endsWith(".docx")).toList();
        }
        int numbered = 0;
        for (Path sample : samples) {
            try (XWPFDocument doc = new XWPFDocument(Files.newInputStream(sample));
                    ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                if (doc.getStyles() == null) continue; // xdocreport needs a styles part
                DocxPdf.convert(doc, out);
                assertTrue(out.size() > 500, sample.toString());
                for (String label : labels(doc)) {
                    numbered++;
                    assertFalse(label.matches(".*%[1-9].*"), sample + ": " + label);
                }
            }
        }
        assertTrue(numbered > 0, "các file mẫu phải có danh sách đánh số");
    }

    @Test
    void formats() {
        assertEquals("XIV", DocxPdf.Numbering.format(14, "upperRoman"));
        assertEquals("ix", DocxPdf.Numbering.format(9, "lowerRoman"));
        assertEquals("AA", DocxPdf.Numbering.format(27, "upperLetter"));
        assertEquals("c", DocxPdf.Numbering.format(3, "lowerLetter"));
        assertEquals("07", DocxPdf.Numbering.format(7, "decimalZero"));
        assertEquals("", DocxPdf.Numbering.format(3, "none"));
    }
}
