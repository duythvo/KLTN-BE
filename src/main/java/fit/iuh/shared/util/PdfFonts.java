package fit.iuh.shared.util;

import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.pdf.BaseFont;
import fr.opensagres.poi.xwpf.converter.pdf.PdfOptions;
import fr.opensagres.xdocreport.itext.extension.font.IFontProvider;
import fr.opensagres.xdocreport.itext.extension.font.ITextFontRegistry;
import java.awt.Color;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.extern.slf4j.Slf4j;

/**
 * Fonts for the DOCX → PDF conversion (xdocreport / iText 2) that keep Vietnamese text.
 *
 * <p>The default registry only knows the fonts of the system font folders; a font missing there
 * (Aptos — the default of recent Word, a cloud font —, Times New Roman on a Linux server…) silently
 * became the built-in Helvetica, whose WinAnsi encoding has no ư ơ đ ạ ố…: those letters vanished
 * from the PDF ("Mẫu số" → "Mu s"). Here a font is used only if it has the Vietnamese letters;
 * otherwise a font of the same kind (serif / sans) that has them is used.
 *
 * <p>Extra font folders: the per-user and Office cloud font folders on Windows, and {@code
 * PDF_FONTS_DIR} (environment variable or system property, several separated by the path separator)
 * — e.g. a folder with the Liberation / DejaVu fonts on a Linux server.
 */
@Slf4j
public final class PdfFonts implements IFontProvider {
    private static final PdfFonts INSTANCE = new PdfFonts();

    /** letters a font must have to be used for Vietnamese text */
    private static final String VIETNAMESE =
            "ăâđêôơưĂÂĐÊÔƠƯạảấầẩẫậắằẳẵặẹẻẽếềểễệỉịọỏốồổỗộớờởỡợụủứừửữựỳỵỷỹ";

    private static final List<String> SERIF =
            List.of(
                    "Times New Roman",
                    "Liberation Serif",
                    "DejaVu Serif",
                    "Noto Serif",
                    "Cambria",
                    "Georgia");
    private static final List<String> SANS =
            List.of(
                    "Arial",
                    "Liberation Sans",
                    "DejaVu Sans",
                    "Noto Sans",
                    "Segoe UI",
                    "Tahoma",
                    "Calibri",
                    "Verdana");
    private static final Set<String> SERIF_HINTS =
            Set.of(
                    "times",
                    "roman",
                    "serif",
                    "cambria",
                    "georgia",
                    "garamond",
                    "book",
                    "palatino",
                    "vni-times",
                    "tinos");

    private static volatile boolean registered;

    /** postscript name + style → has every Vietnamese letter */
    private final Map<String, Boolean> vietnamese = new ConcurrentHashMap<>();

    private final Set<String> warned = ConcurrentHashMap.newKeySet();

    private PdfFonts() {}

    /** Conversion options: Unicode encoding and this font provider. */
    public static PdfOptions options() {
        return PdfOptions.create().fontEncoding(BaseFont.IDENTITY_H).fontProvider(INSTANCE);
    }

    @Override
    public Font getFont(String familyName, String encoding, float size, int style, Color color) {
        register();
        Font font = vietnameseFont(familyName, size, style, color);
        if (font != null) return font;
        List<String> fallbacks = new ArrayList<>(isSerif(familyName) ? SERIF : SANS);
        fallbacks.addAll(isSerif(familyName) ? SANS : SERIF);
        for (String alternative : fallbacks) {
            font = vietnameseFont(alternative, size, style, color);
            if (font != null) {
                if (familyName != null && warned.add(familyName))
                    log.info(
                            "PDF: font \"{}\" không có trên máy chủ hoặc thiếu chữ tiếng Việt, dùng \"{}\"",
                            familyName,
                            alternative);
                return font;
            }
        }
        if (warned.add("\u0000none"))
            log.warn(
                    "PDF: không tìm thấy font nào có chữ tiếng Việt (cài Times New Roman/Arial hoặc Liberation/DejaVu, hoặc đặt PDF_FONTS_DIR)");
        return ITextFontRegistry.getRegistry().getFont(familyName, encoding, size, style, color);
    }

    private Font vietnameseFont(String name, float size, int style, Color color) {
        if (name == null || name.isBlank() || !FontFactory.isRegistered(name)) return null;
        try {
            Font font =
                    FontFactory.getFont(
                            name, BaseFont.IDENTITY_H, BaseFont.EMBEDDED, size, style, color);
            BaseFont base = font.getBaseFont();
            if (base == null) return null;
            String key = base.getPostscriptFontName() + "|" + style;
            return vietnamese.computeIfAbsent(
                            key, k -> VIETNAMESE.chars().allMatch(base::charExists))
                    ? font
                    : null;
        } catch (RuntimeException e) {
            return null; // unreadable / unsupported font file
        }
    }

    private static boolean isSerif(String familyName) {
        if (familyName == null) return true; // Word documents here are mostly Times New Roman
        String lower = familyName.toLowerCase(Locale.ROOT);
        if (lower.contains("sans")) return false;
        return SERIF_HINTS.stream().anyMatch(lower::contains);
    }

    private static void register() {
        if (registered) return;
        synchronized (PdfFonts.class) {
            if (registered) return;
            FontFactory.registerDirectories();
            List<String> extra = new ArrayList<>();
            String local = System.getenv("LOCALAPPDATA");
            if (local != null) {
                extra.add(local + "\\Microsoft\\Windows\\Fonts");
                extra.add(local + "\\Microsoft\\FontCache\\4\\CloudFonts"); // Office cloud fonts
                // (Aptos…)
            }
            String configured = System.getProperty("PDF_FONTS_DIR", System.getenv("PDF_FONTS_DIR"));
            if (configured != null) extra.addAll(List.of(configured.split(File.pathSeparator)));
            extra.add(System.getProperty("user.home") + "/.fonts");
            extra.add(System.getProperty("user.home") + "/.local/share/fonts");
            for (String dir : extra) {
                if (dir.isBlank() || !new File(dir).isDirectory()) continue;
                try {
                    FontFactory.registerDirectory(dir, true);
                } catch (RuntimeException e) {
                    log.warn("PDF: không đọc được thư mục font {}: {}", dir, e.getMessage());
                }
            }
            registered = true;
        }
    }
}
