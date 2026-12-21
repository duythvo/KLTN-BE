package fit.iuh.shared.util;

import static org.junit.jupiter.api.Assertions.*;

import org.apache.poi.xwpf.usermodel.ParagraphAlignment;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STJc;

/** PDF layout fixes: content cells left aligned (header untouched), leading spaces kept. */
class DocxPdfLayoutTest {
    @Test
    void contentCellsAreLeftAlignedButHeaderRowIsKept() {
        try (var doc = new XWPFDocument()) {
            var table = doc.createTable(3, 1);
            for (var row : table.getRows())
                row.getCell(0).getParagraphs().get(0).setAlignment(ParagraphAlignment.BOTH);
            table.getRow(0)
                    .getCell(0)
                    .getParagraphs()
                    .get(0)
                    .setAlignment(ParagraphAlignment.CENTER);

            new DocxPdf.Layout(doc).apply();

            assertEquals(STJc.CENTER, jc(table.getRow(0).getCell(0).getParagraphs().get(0)));
            assertEquals(STJc.LEFT, jc(table.getRow(1).getCell(0).getParagraphs().get(0)));
            assertEquals(STJc.LEFT, jc(table.getRow(2).getCell(0).getParagraphs().get(0)));
        } catch (java.io.IOException e) {
            fail(e);
        }
    }

    @Test
    void justifiedHeaderRowStaysJustified() {
        try (var doc = new XWPFDocument()) {
            var table = doc.createTable(2, 1);
            table.getRow(0).getCell(0).getParagraphs().get(0).setAlignment(ParagraphAlignment.BOTH);
            new DocxPdf.Layout(doc).apply();
            assertEquals(STJc.BOTH, jc(table.getRow(0).getCell(0).getParagraphs().get(0)));
        } catch (java.io.IOException e) {
            fail(e);
        }
    }

    @Test
    void leadingSpacesBecomeNoBreakSpaces() {
        try (var doc = new XWPFDocument()) {
            var p = doc.createParagraph();
            p.createRun().setText("   ");
            p.createRun().setText("  Tác giả  sáng kiến");
            new DocxPdf.Layout(doc).apply();
            assertEquals("   ", p.getRuns().get(0).text());
            assertEquals("  Tác giả  sáng kiến", p.getRuns().get(1).text());
        } catch (java.io.IOException e) {
            fail(e);
        }
    }

    private static Object jc(org.apache.poi.xwpf.usermodel.XWPFParagraph p) {
        return p.getCTP().getPPr().getJc().getVal();
    }
}
