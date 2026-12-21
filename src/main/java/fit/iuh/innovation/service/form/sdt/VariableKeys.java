package fit.iuh.innovation.service.form.sdt;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Collection;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Variable-key rules shared with the frontend (src/lib/docx-scan/markers.ts slug with maxWords).
 * "Biến này dài quá trời đấy" -> "bien_nay_dai_qua" (max 4 words).
 */
public final class VariableKeys {
    public static final int DEFAULT_MAX_WORDS = 4;
    public static final String TAG_PREFIX = "kltn:";
    public static final String TABLE_TAG_PREFIX = "kltn:table:";

    private VariableKeys() {}

    public static String slug(String text) {
        return slug(text, DEFAULT_MAX_WORDS);
    }

    public static String slug(String text, int maxWords) {
        if (text == null) return "bien";
        String ascii =
                Normalizer.normalize(text, Normalizer.Form.NFD)
                        .replaceAll("\\p{M}", "")
                        .replace('đ', 'd')
                        .replace('Đ', 'D')
                        .toLowerCase(Locale.ROOT);
        String joined =
                Arrays.stream(ascii.split("[^a-z0-9]+"))
                        .filter(s -> !s.isBlank())
                        .limit(Math.max(1, maxWords))
                        .collect(Collectors.joining("_"));
        if (joined.isEmpty()) return "bien";
        return Character.isDigit(joined.charAt(0)) ? "field_" + joined : joined;
    }

    public static String unique(String base, Collection<String> existing) {
        if (!existing.contains(base)) return base;
        int i = 2;
        while (existing.contains(base + "_" + i)) i++;
        return base + "_" + i;
    }

    public static boolean isValidKey(String key) {
        return key != null && key.matches("[A-Za-z_][A-Za-z0-9_]{0,63}");
    }
}
