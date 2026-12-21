package fit.iuh.shared.util;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayOutputStream;
import java.math.BigInteger;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFStyle;
import org.junit.jupiter.api.Test;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTStyle;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STLineSpacingRule;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.STStyleType;

/**
 * Paragraphs with only before/after spacing: xdocreport drew every wrapped line on top of the
 * previous one.
 */
class DocxPdfLineSpacingTest {
    static void style(XWPFDocument doc, String id, String basedOn, Integer line) {
        CTStyle s = CTStyle.Factory.newInstance();
        s.setStyleId(id);
        s.setType(STStyleType.PARAGRAPH);
        if (basedOn != null) s.addNewBasedOn().setVal(basedOn);
        if (line != null) {
            var sp = s.addNewPPr().addNewSpacing();
            sp.setLine(BigInteger.valueOf(line));
            sp.setLineRule(STLineSpacingRule.AUTO);
        }
        doc.createStyles().addStyle(new XWPFStyle(s));
    }

    static XWPFParagraph paragraph(XWPFDocument doc, String style) {
        XWPFParagraph p = doc.createParagraph();
        if (style != null) p.setStyle(style);
        var ppr = p.getCTP().isSetPPr() ? p.getCTP().getPPr() : p.getCTP().addNewPPr();
        var sp = ppr.addNewSpacing();
        sp.setBefore(BigInteger.valueOf(240));
        sp.setAfter(BigInteger.valueOf(240));
        p.createRun()
                .setText(
                        "Tôi (chúng tôi) xin cam đoan mọi thông tin trên trong đơn là trung thực, đúng sự thật và hoàn toàn chịu trách nhiệm trước pháp luật.");
        return p;
    }

    @Test
    void inheritsLineSpacingFromTheStyleChainOrSingle() throws Exception {
        try (var doc = new XWPFDocument()) {
            style(doc, "Base", null, 360);
            style(doc, "Child", "Base", null);
            XWPFParagraph inherited = paragraph(doc, "Child");
            XWPFParagraph plain = paragraph(doc, null);
            var own = paragraph(doc, null).getCTP().getPPr().getSpacing();
            own.setLine(BigInteger.valueOf(480));

            new DocxPdf.LineSpacing(doc).complete();

            assertEquals(
                    "360", inherited.getCTP().getPPr().getSpacing().xgetLine().getStringValue());
            assertEquals("240", plain.getCTP().getPPr().getSpacing().xgetLine().getStringValue());
            assertEquals(
                    STLineSpacingRule.AUTO, plain.getCTP().getPPr().getSpacing().getLineRule());
            assertEquals("480", own.xgetLine().getStringValue()); // explicit value untouched
            assertEquals(
                    "240", inherited.getCTP().getPPr().getSpacing().xgetBefore().getStringValue());

            var sect = doc.getDocument().getBody().addNewSectPr();
            sect.addNewPgSz().setW(BigInteger.valueOf(11906));
            sect.getPgSz().setH(BigInteger.valueOf(16838));
            var saved = new ByteArrayOutputStream();
            doc.write(saved);
            try (var reopened =
                    new XWPFDocument(new java.io.ByteArrayInputStream(saved.toByteArray()))) {
                var out = new ByteArrayOutputStream();
                DocxPdf.convert(reopened, out);
                assertTrue(out.size() > 0);
            }
        }
    }
}
