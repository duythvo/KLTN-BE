package fit.iuh.evaluation.template;

import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.service.form.marker.MarkerTemplateValidator;
import fit.iuh.innovation.service.form.marker.MarkerValueValidator;
import fit.iuh.innovation.service.form.sdt.*;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/** Mỗi mẫu dựng sẵn qua được đúng bộ kiểm tra của nút "Lưu mẫu", mỗi biến lấy đúng dữ liệu, dòng hướng dẫn đã bỏ, điền được. */
class EesDefaultTemplatesTest {
    final EesDataCatalog catalog = new EesDataCatalog();
    final EesDefaultTemplates builder = new EesDefaultTemplates(catalog, null, null);
    final SdtInspector inspector = new SdtInspector();
    final SdtTemplateValidator sdt = new SdtTemplateValidator(new MarkerTemplateValidator(), inspector);

    static byte[] source(String code) throws Exception {
        try (InputStream in = EesDefaultTemplatesTest.class.getResourceAsStream("/template/evaluation/defaults/" + code + ".docx")) {
            return Objects.requireNonNull(in, code).readAllBytes();
        }
    }

    static String text(byte[] docx) {
        return DocxXml.open(docx).doc(DocxXml.DOCUMENT).getDocumentElement().getTextContent();
    }

    @Test void everyDefaultTemplateIsConfiguredLikeTheEditorWouldSaveIt() throws Exception {
        List<String> report = new ArrayList<>();
        for (var slot : catalog.catalog().slots()) {
            String code = slot.code();
            var converted = builder.convert(code, source(code));
            var fields = builder.fields(code, converted);
            var normalized = sdt.validate(null, converted.docx(), fields); // = MarkerTemplateService.save
            for (var f : normalized) if (f.source() != null && "system".equals(f.source().kind())) catalog.validate(f); // = validateConfiguration
            assertFalse(text(converted.docx()).matches("(?s).*\\{[%#/]?[A-Za-z_]+}.*"), code + ": còn {tenBien} chưa quét");
            long manual = fields.stream().filter(f -> f.source() == null).count();
            report.add(code + ": " + fields.size() + " biến, " + manual + " người điền nhập " + fields.stream().filter(f -> f.source() == null).map(MarkerFieldSchema::name).toList());
            // điền thử: Word mở được, không còn ô [mã]
            Map<String, Object> values = new HashMap<>();
            for (var f : normalized) values.put(f.name(), sample(f));
            var fill = new SdtFillServiceImpl(sdt, new MarkerValueValidator(), inspector);
            byte[] out = fill.fill(converted.docx(), normalized, values, false, true);
            // để mở thử bằng Word: target/ees-defaults/<MÃ>.docx (mẫu) và <MÃ>.filled.docx (đã điền)
            var dir = java.nio.file.Path.of("target", "ees-defaults");
            java.nio.file.Files.createDirectories(dir);
            java.nio.file.Files.write(dir.resolve(code + ".docx"), converted.docx());
            java.nio.file.Files.write(dir.resolve(code + ".filled.docx"), out);
            assertFalse(text(out).contains("[" + normalized.getFirst().name() + "]"), code);
        }
        System.out.println(String.join("\n", report));
    }

    /** Ảnh chữ ký nhìn thấy được (khung đỏ, gạch chéo) để soát vị trí trên bản in. */
    static final String SIGNATURE = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAASwAAABuCAIAAAAS+LnxAAAC0UlEQVR4nO3c0W3bMBiFUbHoTh2i82aITMUC7ZtspIFN6ZL8z1kggoEPpK+FtN77AeT8CP5t4DiOn/8+hc/WfBxws19/76FOQggTIYSJEOb4Tvh4TwWu8Li/OAkhTIQQJkIIEyGEiRDCRAhhIoQwEUKYCCFMhBAmQggTIYSJEMJECGEihDARQpgIIUyEECZCCBMhhIkQwkQIA7T2MfJfHgKXVjcywtY+ev896lGgSHWDT8LTk2mSPbTLkhsc4Sm51j40yaLajdVd+J3wv006Ktmpuj7ou9iFw8zjIzoqCWrTVJdcR11fWai6ftfomPyJQpNUOOhW+p1QkxSpbt4IT8w87FrdMhGemHkKaptWt2qEj1xf99MWmVLGWjjCE00up8hBVyjCE01OSHW1Ijwx80So7juqRHhi5rmI6l5QNMJHrq+vqTmljCXC5zT5lIPuCiL8lrJNqu4GInzFxjOP6u4nwuozj+riRFju+mpKmY0IN2/SQTc/Ee7WpOqWI8LlZx7VrU6ES848w/8EQSLcn+QmJ8LpuF5WI8Ldqpvq5xC+Q4S7nXUbv82zKxFufsNc+m2eIkRY7q2Umd/mqUmE1acUTcaJsFx1X9Pk/URYvbqvmXluIMLnylb3NTPPFUS4wJQyM9fX9xWN0EF3EU2+oEqEqovQZOkIVTchM8/mEapuOWae5SM0peynl3ybZ5kIHXQF9RpNzhuh6ijS5EQRqo6aM08yQtUx0Lozz60RmlK4U1/k+nphhA46ptJnbXJkhKpjIX2aJt+KUHVso+dmnruHmUlu4TDPzHNthJJjG/2y6+vgCFVH2SaPV70boergeC+EHwqErLciBN4nQggTIYSJEMJECGEihDARQpgIIUyEECZCCBMhhIkQwkQIYSKEMBFCmAghTIQQJkIIEyGEiRDCnvy3tc/WEk8CRTkJIUyEECZCCGu99/QzQGlOQjiy/gBpIsZqj/4uCAAAAABJRU5ErkJggg==";

    /** Dữ liệu mẫu: chữ = nhãn của biến (thấy biến nào nằm đâu), chữ ký = ảnh khung đỏ. */
    static Object sample(MarkerFieldSchema f) {
        if ("signature".equals(f.type())) return SIGNATURE;
        if (f.columns() != null) { Map<String, Object> row = new HashMap<>(); f.columns().forEach(c -> row.put(c.name(), "«" + c.label() + "»")); return List.of(row, row); }
        return "«" + f.label() + "»";
    }

    @Test void guidanceLinesAreDropped() throws Exception {
        var toTrinh = text(PlaceholderConverter.convert(source("MAU_1_TO_TRINH"), EesDefaultTemplates.GUIDANCE.get("MAU_1_TO_TRINH"), p -> p).docx());
        assertFalse(toTrinh.contains("Ghi chú"));
        assertFalse(toTrinh.contains("kẹp thành 01 tập"));
        assertTrue(toTrinh.contains("TỜ TRÌNH"));
        var mau03 = text(PlaceholderConverter.convert(source("MAU_03"), EesDefaultTemplates.GUIDANCE.get("MAU_03"), p -> p).docx());
        assertFalse(mau03.contains("Tham khảo nội dung"));
        assertTrue(mau03.contains("BÍ THƯ"));
        var mau06 = text(PlaceholderConverter.convert(source("MAU_06_CSTDCS"), EesDefaultTemplates.GUIDANCE.get("MAU_06_CSTDCS"), p -> p).docx());
        assertFalse(mau06.contains("Khai thông tin đánh giá"));
        assertFalse(mau06.contains("đồng tác giả"), "đoạn chỉ hiện theo cờ đã bỏ");
    }

    @Test void theDecisionListOfLdttTakesTheSystemListBySchoolStage() throws Exception {
        var converted = builder.convert("QD_KHEN_THUONG", source("QD_KHEN_THUONG"));
        var fields = builder.fields("QD_KHEN_THUONG", converted);
        var ldtt = fields.stream().filter(f -> f.name().equals("ldtt")).findFirst().orElseThrow();
        // mã biến tiếng Việt viết tắt, dữ liệu giữ mã danh mục
        assertEquals(List.of("stt", "ho_ten", "don_vi"), ldtt.columns().stream().map(MarkerFieldSchema::name).toList());
        var number = fields.stream().filter(f -> f.name().equals("so_qd")).findFirst().orElseThrow();
        assertEquals("decisionNumber", number.source().key());
        assertTrue(fields.stream().allMatch(f -> f.name().matches("[a-z][a-z0-9_]*")), fields.stream().map(MarkerFieldSchema::name).toList().toString());
        assertEquals("table", ldtt.type());
        assertEquals("awardList", ldtt.source().key());
        assertEquals("SCHOOL", ldtt.source().params().get("stage"));
        assertEquals(List.of("stt", "fullName", "departmentName"), ldtt.columns().stream().map(c -> c.source().key()).toList());
    }
}
