package fit.iuh.innovation.service.form.sdt;

import static fit.iuh.innovation.service.form.sdt.SdtEngineTest.*;
import static org.junit.jupiter.api.Assertions.*;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.service.form.SdtFillService;
import fit.iuh.innovation.service.form.impl.SdtFillServiceImpl;
import fit.iuh.innovation.service.form.marker.MarkerTemplateValidator;
import fit.iuh.innovation.service.form.marker.MarkerValueValidator;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipInputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class SdtFillServiceTest {
    final SdtInspector inspector = new SdtInspector();
    final SdtTemplateValidator validator =
            new SdtTemplateValidator(new MarkerTemplateValidator(), inspector);
    final SdtFillService service =
            new SdtFillServiceImpl(validator, new MarkerValueValidator(), inspector);
    final TableFieldTransformer tables = new TableFieldTransformer(new TableClassifier());

    static String text(String key) {
        return "<w:sdt><w:sdtPr><w:rPr><w:b/></w:rPr><w:alias w:val=\""
                + key
                + "\"/><w:tag w:val=\"kltn:"
                + key
                + "\"/><w:text/></w:sdtPr>"
                + "<w:sdtContent><w:r><w:rPr><w:b/></w:rPr><w:t>["
                + key
                + "]</w:t></w:r></w:sdtContent></w:sdt>";
    }

    static String option(String key, String opt) {
        return "<w:sdt><w:sdtPr><w:tag w:val=\"kltn:"
                + key
                + ":"
                + opt
                + "\"/><w14:checkbox><w14:checked w14:val=\"0\"/></w14:checkbox></w:sdtPr>"
                + "<w:sdtContent><w:r><w:t>☐</w:t></w:r></w:sdtContent></w:sdt>";
    }

    static MarkerFieldSchema field(String name, String type) {
        return new MarkerFieldSchema(
                name, name, type, null, null, null, null, null, null, null, 1.0);
    }

    byte[] template() throws Exception {
        String body =
                "<w:p><w:r><w:t xml:space=\"preserve\">Họ và tên: </w:t></w:r>"
                        + text("ho_va_ten")
                        + "</w:p>"
                        + "<w:p><w:r><w:t xml:space=\"preserve\">Ngày: </w:t></w:r>"
                        + text("ngay_ky")
                        + "</w:p>"
                        + "<w:p>"
                        + option("gioi_tinh", "nam")
                        + "<w:r><w:t xml:space=\"preserve\"> Nam </w:t></w:r>"
                        + option("gioi_tinh", "nu")
                        + "<w:r><w:t> Nữ</w:t></w:r></w:p>"
                        + "<w:p>"
                        + text("chu_ky")
                        + "</w:p>"
                        + twoLevelHeaderTable(true);
        String withNs = body; // w14 namespace declared on the root below
        byte[] raw = docx(withNs);
        // add w14 namespace on root
        raw = rewriteRoot(raw);
        return tables.apply(raw, 0, "thanh_vien", null).docx();
    }

    static byte[] rewriteRoot(byte[] docx) throws Exception {
        // SdtEngineTest.docx only declares w:, re-create with w14 too
        String marker = "xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"";
        var entries = new LinkedHashMap<String, byte[]>();
        try (var zip = new ZipInputStream(new ByteArrayInputStream(docx))) {
            for (var e = zip.getNextEntry(); e != null; e = zip.getNextEntry())
                entries.put(e.getName(), zip.readAllBytes());
        }
        String doc =
                new String(entries.get("word/document.xml"), StandardCharsets.UTF_8)
                        .replace(marker, marker + " xmlns:w14=\"" + DocxXml.W14 + "\"");
        entries.put("word/document.xml", doc.getBytes(StandardCharsets.UTF_8));
        var out = new ByteArrayOutputStream();
        try (var zip = new java.util.zip.ZipOutputStream(out)) {
            for (var e : entries.entrySet()) {
                zip.putNextEntry(new java.util.zip.ZipEntry(e.getKey()));
                zip.write(e.getValue());
                zip.closeEntry();
            }
        }
        return out.toByteArray();
    }

    List<MarkerFieldSchema> schema() {
        var gender =
                new MarkerFieldSchema(
                        "gioi_tinh",
                        "Giới tính",
                        "radio",
                        null,
                        List.of("Nam", "Nữ"),
                        List.of("nam", "nu"),
                        null,
                        null,
                        null,
                        null,
                        1.0);
        var table =
                new MarkerFieldSchema(
                        "thanh_vien",
                        "Thành viên",
                        "table",
                        null,
                        null,
                        null,
                        List.of(
                                field("stt", "number"),
                                field("ho_va_ten", "text"),
                                field("nam_sinh", "number"),
                                field("bien_nay_dai_qua", "text")),
                        null,
                        null,
                        null,
                        1.0);
        return List.of(
                field("ho_va_ten", "text"),
                field("ngay_ky", "date"),
                gender,
                field("chu_ky", "signature"),
                table);
    }

    public static String png() throws Exception {
        var img = new BufferedImage(300, 100, BufferedImage.TYPE_INT_ARGB);
        var g = img.createGraphics();
        g.drawLine(10, 80, 290, 20);
        g.dispose();
        var out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
    }

    @Test
    void templateValidatesAgainstSchema() throws Exception {
        assertEquals(5, validator.validate(template(), template(), schema()).size());
    }

    @Test
    void validatorRejectsUnplacedFieldsAndUnknownControls() throws Exception {
        var extra = new ArrayList<>(schema());
        extra.add(field("chuc_vu", "text"));
        var ex =
                assertThrows(
                        MarkerTemplateValidationException.class,
                        () -> validator.validate(template(), template(), extra));
        assertTrue(
                ex.getMessage().contains("chuc_vu")
                        || String.valueOf(ex.getIssues()).contains("chuc_vu"));
        var missing = schema().subList(1, schema().size());
        assertThrows(
                MarkerTemplateValidationException.class,
                () -> validator.validate(template(), template(), missing));
    }

    @Test
    void fillsEveryKindAndRemovesControls() throws Exception {
        Map<String, Object> values = new HashMap<>();
        values.put("ho_va_ten", "Nguyễn Văn A");
        values.put("ngay_ky", "2026-11-08");
        values.put("gioi_tinh", "nu");
        values.put("chu_ky", png());
        values.put(
                "thanh_vien",
                List.of(
                        Map.of(
                                "stt",
                                "1",
                                "ho_va_ten",
                                "Trần B",
                                "nam_sinh",
                                "1990",
                                "bien_nay_dai_qua",
                                "x"),
                        Map.of(
                                "stt",
                                "2",
                                "ho_va_ten",
                                "Lê C",
                                "nam_sinh",
                                "1985",
                                "bien_nay_dai_qua",
                                "y")));
        byte[] out = service.fill(template(), schema(), values, true, true);

        assertTrue(inspector.inspect(out).isEmpty(), "không còn content control kltn");
        var pkg = DocxXml.open(out);
        String text = DocxXml.text(pkg.doc(DocxXml.DOCUMENT).getDocumentElement());
        assertTrue(text.contains("Họ và tên: Nguyễn Văn A"), text);
        assertTrue(text.contains("08/11/2026"));
        assertTrue(text.contains("☐ Nam ☒ Nữ"), text);
        assertTrue(text.contains("Trần B") && text.contains("Lê C") && text.contains("1.985"));
        assertEquals(
                4,
                TableClassifier.rows(
                                TableClassifier.bodyTables(pkg.doc(DocxXml.DOCUMENT)).getFirst())
                        .size(),
                "2 header + 2 dòng dữ liệu");
        String xml = new String(pkg.write(), StandardCharsets.ISO_8859_1);
        assertTrue(xml.contains("word/media/kltn_"), "ảnh chữ ký được thêm vào package");
        var bold = pkg.doc(DocxXml.DOCUMENT).getElementsByTagNameNS(DocxXml.W, "b");
        assertTrue(bold.getLength() > 0, "giữ định dạng của run trong biến");
    }

    @Test
    void keepingControlsAllowsRefill() throws Exception {
        Map<String, Object> values =
                Map.of("ho_va_ten", "A", "gioi_tinh", "nam", "thanh_vien", List.of());
        byte[] out = service.fill(template(), schema(), values, false, false);
        assertTrue(
                inspector.inspect(out).stream()
                        .anyMatch(c -> c.key() != null && c.key().equals("ho_va_ten")));
    }

    @Test
    void missingRequiredValueIsRejectedWhenStrict() {
        assertThrows(
                MarkerTemplateValidationException.class,
                () -> service.fill(template(), schema(), Map.of(), true, true));
    }
}
