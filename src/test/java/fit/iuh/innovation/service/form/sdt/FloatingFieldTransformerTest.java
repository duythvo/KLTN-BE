package fit.iuh.innovation.service.form.sdt;

import static fit.iuh.innovation.service.form.sdt.SdtEngineTest.docx;
import static fit.iuh.innovation.service.form.sdt.SdtFillServiceTest.field;
import static fit.iuh.innovation.service.form.sdt.SdtFillServiceTest.text;
import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.service.form.SdtFillService;
import fit.iuh.innovation.service.form.impl.SdtFillServiceImpl;
import fit.iuh.innovation.service.form.marker.MarkerTemplateValidator;
import fit.iuh.innovation.service.form.marker.MarkerValueValidator;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FloatingFieldTransformerTest {
    final FloatingFieldTransformer floating = new FloatingFieldTransformer();
    final SdtInspector inspector = new SdtInspector();
    final SdtTemplateValidator validator =
            new SdtTemplateValidator(new MarkerTemplateValidator(), inspector);
    final SdtFillService fill =
            new SdtFillServiceImpl(validator, new MarkerValueValidator(), inspector);

    static String xml(byte[] docx) {
        return new String(raw(docx), StandardCharsets.UTF_8);
    }

    static byte[] raw(byte[] docx) {
        try (var zip = new java.util.zip.ZipInputStream(new java.io.ByteArrayInputStream(docx))) {
            for (var e = zip.getNextEntry(); e != null; e = zip.getNextEntry())
                if (e.getName().equals(DocxXml.DOCUMENT)) return zip.readAllBytes();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        throw new IllegalStateException("no document.xml");
    }

    byte[] template() throws Exception {
        return docx(
                "<w:p><w:r><w:t xml:space=\"preserve\">Nơi cấp: </w:t></w:r>"
                        + text("noi_cap")
                        + "<w:r><w:t xml:space=\"preserve\"> hết.</w:t></w:r></w:p>");
    }

    @Test
    void floatsAnInlineVariableIntoATextBoxAnchoredToTheSameParagraph() throws Exception {
        byte[] out =
                floating.apply(
                        template(),
                        new FloatingFieldTransformer.FloatSpec(
                                "noi_cap",
                                null,
                                "floating",
                                150.0,
                                24.0,
                                "TopAndBottom",
                                72.0,
                                6.0));
        String doc = xml(out);
        assertTrue(doc.contains("mc:Choice Requires=\"wps\""), doc);
        assertTrue(doc.contains("<wp:wrapTopAndBottom/>"));
        assertTrue(
                doc.contains("<wp:posOffset>914400</wp:posOffset>"),
                "72pt from the page edge = 914400 EMU");
        assertTrue(doc.contains("cx=\"1905000\""));
        assertTrue(
                doc.matches("(?s).*<w:document[^>]*xmlns:wps=.*"),
                "wps declared on the root for Requires");
        // The control now lives inside the text box, in the paragraph that held it.
        var controls = inspector.inspect(out);
        assertEquals(1, controls.size());
        assertNotNull(
                FloatingFieldTransformer.ancestor(
                        controls.getFirst().element(), DocxXml.W, "txbxContent"));
        assertTrue(
                DocxXml.text(DocxXml.open(out).doc(DocxXml.DOCUMENT).getDocumentElement())
                        .contains("Nơi cấp: "));

        // Filling still works and keeps the box; removing controls leaves the text in the box.
        byte[] filled =
                fill.fill(
                        out,
                        List.of(field("noi_cap", "text")),
                        Map.of("noi_cap", "Công an TP.HCM"),
                        true,
                        true);
        String f = xml(filled);
        assertTrue(f.contains("Công an TP.HCM"));
        assertTrue(f.contains("txbxContent"));
        assertFalse(f.contains("kltn:noi_cap\"/>") && f.contains("<w:sdt>"));
    }

    @Test
    void updatesWrapAndSizeThenReturnsInline() throws Exception {
        byte[] floated =
                floating.apply(
                        template(),
                        new FloatingFieldTransformer.FloatSpec(
                                "noi_cap", null, null, null, null, null, null, null));
        assertTrue(xml(floated).contains("<wp:wrapSquare wrapText=\"bothSides\"/>"));
        byte[] behind =
                floating.apply(
                        floated,
                        new FloatingFieldTransformer.FloatSpec(
                                "noi_cap", null, "floating", 200.0, null, "Behind", null, null));
        String b = xml(behind);
        assertTrue(b.contains("<wp:wrapNone/>"));
        assertTrue(b.contains("behindDoc=\"1\""));
        assertTrue(b.contains("cx=\"2540000\""));
        assertEquals(1, b.split("<wp:anchor ", -1).length - 1, "update must not add a second box");

        byte[] inline =
                floating.apply(
                        behind,
                        new FloatingFieldTransformer.FloatSpec(
                                "noi_cap", null, "inline", null, null, null, null, null));
        String i = xml(inline);
        assertFalse(i.contains("wp:anchor"));
        assertTrue(
                DocxXml.text(DocxXml.open(inline).doc(DocxXml.DOCUMENT).getDocumentElement())
                        .contains("Nơi cấp: [noi_cap] hết."));
    }

    @Test
    void rejectsUnknownVariablesAndBadWrap() throws Exception {
        assertThrows(
                MarkerTemplateValidationException.class,
                () ->
                        floating.apply(
                                template(),
                                new FloatingFieldTransformer.FloatSpec(
                                        "khong_co", null, null, null, null, null, null, null)));
        assertThrows(
                MarkerTemplateValidationException.class,
                () ->
                        floating.apply(
                                template(),
                                new FloatingFieldTransformer.FloatSpec(
                                        "noi_cap", null, null, null, null, "Zigzag", null, null)));
    }
}
