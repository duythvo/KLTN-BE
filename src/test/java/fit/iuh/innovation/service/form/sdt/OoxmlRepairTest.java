package fit.iuh.innovation.service.form.sdt;

import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.service.form.impl.SdtFillServiceImpl;
import fit.iuh.innovation.service.form.marker.MarkerTemplateValidator;
import fit.iuh.innovation.service.form.marker.MarkerValueValidator;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/**
 * Word refuses a picture anchor holding both wp:align and wp:posOffset ("Word experienced an error
 * trying to open the file"); the web editor wrote exactly that for floating signature frames.
 */
class OoxmlRepairTest {
    static final String WP = OoxmlRepair.WP;

    /** A signature frame as exported by the editor before the fix: align + offset in positionH. */
    static String brokenFrame(String key) {
        return "<w:sdt><w:sdtPr><w:alias w:val=\"Chữ ký\"/><w:tag w:val=\"kltn:"
                + key
                + "\"/><w:richText/></w:sdtPr><w:sdtContent><w:r><w:drawing>"
                + "<wp:anchor xmlns:wp=\""
                + WP
                + "\" distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\" simplePos=\"0\" relativeHeight=\"1\" behindDoc=\"0\" locked=\"0\" layoutInCell=\"1\" allowOverlap=\"1\">"
                + "<wp:simplePos x=\"0\" y=\"0\"/>"
                + "<wp:positionH relativeFrom=\"column\"><wp:posOffset>0</wp:posOffset><wp:align>left</wp:align></wp:positionH>"
                + "<wp:positionV relativeFrom=\"paragraph\"><wp:posOffset>12700</wp:posOffset></wp:positionV>"
                + "<wp:extent cx=\"1905000\" cy=\"762000\"/><wp:effectExtent l=\"0\" t=\"0\" r=\"0\" b=\"0\"/><wp:wrapTopAndBottom/>"
                + "<wp:docPr id=\"1003\" name=\""
                + key
                + "\"/>"
                + "<a:graphic xmlns:a=\"http://schemas.openxmlformats.org/drawingml/2006/main\"><a:graphicData uri=\"http://schemas.openxmlformats.org/drawingml/2006/picture\">"
                + "<pic:pic xmlns:pic=\"http://schemas.openxmlformats.org/drawingml/2006/picture\"><pic:blipFill>"
                + "<a:blip xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\" r:embed=\"rIdFrame\"/></pic:blipFill>"
                + "<pic:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"1905000\" cy=\"762000\"/></a:xfrm></pic:spPr></pic:pic></a:graphicData></a:graphic>"
                + "</wp:anchor></w:drawing></w:r></w:sdtContent></w:sdt>";
    }

    static String positions(byte[] docx) {
        String xml = FloatingFieldTransformerTest.xml(docx);
        int a = xml.indexOf("positionH");
        return xml.substring(a - 4, xml.indexOf("<wp:extent", a));
    }

    @Test
    void removesAlignmentWhenAnOffsetIsPresent() throws Exception {
        byte[] broken = SdtEngineTest.docx("<w:p>" + brokenFrame("chu_ky") + "</w:p>");
        byte[] repaired = OoxmlRepair.repair(broken);
        String pos = positions(repaired);
        assertFalse(pos.contains("align"), pos);
        assertTrue(pos.contains("<wp:posOffset>0</wp:posOffset></wp:positionH>"), pos);
        assertTrue(pos.contains("<wp:posOffset>12700</wp:posOffset></wp:positionV>"), pos);
        assertSame(repaired, OoxmlRepair.repair(repaired), "a clean package is returned untouched");
    }

    @Test
    void alignmentAloneIsValidAndKept() throws Exception {
        String alignedOnly =
                brokenFrame("chu_ky")
                        .replace("<wp:posOffset>0</wp:posOffset><wp:align>", "<wp:align>");
        byte[] docx = SdtEngineTest.docx("<w:p>" + alignedOnly + "</w:p>");
        assertSame(docx, OoxmlRepair.repair(docx));
    }

    @Test
    void generatedDocumentsOfOldTemplatesOpenInWord() throws Exception {
        var inspector = new SdtInspector();
        var fill =
                new SdtFillServiceImpl(
                        new SdtTemplateValidator(new MarkerTemplateValidator(), inspector),
                        new MarkerValueValidator(),
                        inspector);
        byte[] template = SdtEngineTest.docx("<w:p>" + brokenFrame("chu_ky") + "</w:p>");
        var field =
                new MarkerFieldSchema(
                        "chu_ky",
                        "Chữ ký",
                        "signature",
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        1.0);
        byte[] out =
                fill.fill(
                        template,
                        List.of(field),
                        Map.of("chu_ky", SdtFillServiceTest.png()),
                        true,
                        true);
        assertFalse(positions(out).contains("align"), "file tạo ra không còn align + offset");
    }
}
