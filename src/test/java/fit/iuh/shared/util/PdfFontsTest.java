package fit.iuh.shared.util;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.lowagie.text.Font;
import com.lowagie.text.pdf.PdfDictionary;
import com.lowagie.text.pdf.PdfName;
import com.lowagie.text.pdf.PdfReader;
import fr.opensagres.poi.xwpf.converter.pdf.PdfConverter;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;

/**
 * DOCX → PDF keeps Vietnamese letters even when the document's font is not installed on the server:
 * such a font used to become the built-in Helvetica (WinAnsi), and ư ơ đ ạ ố… vanished ("Mẫu số" →
 * "Mu s").
 */
class PdfFontsTest {
    static final String VIETNAMESE = "Người đánh giá xếp loại: ư ơ đ ạ ố ữ ỹ";
    static final Pattern FONT_RUN = Pattern.compile("/(F\\d+) [\\d.]+ Tf(.*?)ET", Pattern.DOTALL);
    static final Pattern NON_EMPTY_TEXT = Pattern.compile("\\((?:[^)\\\\]|\\\\.)+\\)\\s*Tj");

    private static byte[] pdfWithFont(String family) throws Exception {
        try (InputStream in =
                        PdfFontsTest.class.getResourceAsStream("/docx-marker/mau01/original.docx");
                XWPFDocument doc = new XWPFDocument(in);
                ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.createParagraph().createRun().setText(VIETNAMESE);
            for (var p : doc.getParagraphs()) for (var r : p.getRuns()) r.setFontFamily(family);
            PdfConverter.getInstance().convert(doc, out, PdfFonts.options());
            return out.toByteArray();
        }
    }

    /**
     * Fonts that draw text in the PDF; a font not embedded (the built-in Helvetica…) cannot show
     * Vietnamese.
     */
    private static List<String> fontsDrawingText(byte[] pdf) throws Exception {
        PdfReader reader = new PdfReader(pdf);
        List<String> used = new ArrayList<>();
        for (int p = 1; p <= reader.getNumberOfPages(); p++) {
            PdfDictionary fonts =
                    reader.getPageN(p).getAsDict(PdfName.RESOURCES).getAsDict(PdfName.FONT);
            String content = new String(reader.getPageContent(p), StandardCharsets.ISO_8859_1);
            var m = FONT_RUN.matcher(content);
            while (m.find()) {
                if (!NON_EMPTY_TEXT.matcher(m.group(2)).find())
                    continue; // empty paragraph marker: "()Tj"
                used.add(
                        String.valueOf(
                                fonts.getAsDict(new PdfName(m.group(1))).get(PdfName.BASEFONT)));
            }
        }
        return used;
    }

    private static boolean hasVietnameseFont(String family) {
        Font f = PdfFonts.options().getFontProvider().getFont(family, null, 12, Font.NORMAL, null);
        return f.getBaseFont() != null
                && f.getBaseFont()
                        .getPostscriptFontName()
                        .replace(" ", "")
                        .startsWith(family.replace(" ", ""))
                && "ươđạố".chars().allMatch(f.getBaseFont()::charExists);
    }

    @Test
    void missingFontFallsBackToAnEmbeddedFontWithVietnameseLetters() throws Exception {
        assumeTrue(hasVietnameseFont("Arial"), "máy chạy test không có Arial");
        Set<String> used = new HashSet<>(fontsDrawingText(pdfWithFont("Font Không Tồn Tại Sans")));
        assertFalse(used.isEmpty());
        for (String font : used)
            assertTrue(
                    font.contains("+"),
                    "chữ phải được vẽ bằng font nhúng (không phải Helvetica có sẵn): " + used);
        // the paragraphs set to the missing sans font (the tables keep their Times New Roman)
        assertTrue(
                used.stream().anyMatch(f -> f.contains("+Arial")),
                "font không chân thiếu → thay bằng Arial: " + used);
    }

    @Test
    void installedFontIsKept() throws Exception {
        assumeTrue(hasVietnameseFont("Times New Roman"), "máy không có Times New Roman");
        Set<String> used = new HashSet<>(fontsDrawingText(pdfWithFont("Times New Roman")));
        assertFalse(used.isEmpty());
        assertTrue(used.stream().allMatch(f -> f.contains("+TimesNewRoman")), used.toString());
    }

    @Test
    void boldAndItalicKeepTheirFace() {
        assumeTrue(hasVietnameseFont("Times New Roman"), "máy không có Times New Roman");
        var provider = PdfFonts.options().getFontProvider();
        String bold =
                provider.getFont("Times New Roman", null, 12, Font.BOLD, null)
                        .getBaseFont()
                        .getPostscriptFontName();
        String italic =
                provider.getFont("Times New Roman", null, 12, Font.ITALIC, null)
                        .getBaseFont()
                        .getPostscriptFontName();
        assertTrue(bold.contains("Bold"), bold);
        assertTrue(italic.contains("Italic"), italic);
    }
}
