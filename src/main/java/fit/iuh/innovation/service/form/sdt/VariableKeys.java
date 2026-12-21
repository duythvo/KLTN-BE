package fit.iuh.innovation.service.form.sdt;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Collection;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Quy tắc khóa biến dùng chung với frontend (src/lib/docx-scan/markers.ts, slug có maxWords). "Biến
 * này dài quá trời đấy" -> "bien_nay_dai_qua" (tối đa 4 từ).
 */
public final class VariableKeys {
    public static final int DEFAULT_MAX_WORDS = 4;
    public static final String TAG_PREFIX = "kltn:";
    public static final String TABLE_TAG_PREFIX = "kltn:table:";

    private VariableKeys() {}

    /** Khóa biến từ nhãn với số từ mặc định. */
    public static String slug(String text) {
        return slug(text, DEFAULT_MAX_WORDS);
    }

    /** Khóa biến từ nhãn: bỏ dấu, chữ thường, nối bằng "_", tối đa {@code maxWords} từ. */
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

    /** Khóa không trùng: thêm hậu tố "_2", "_3"… khi đã tồn tại. */
    public static String unique(String base, Collection<String> existing) {
        if (!existing.contains(base)) return base;
        int i = 2;
        while (existing.contains(base + "_" + i)) i++;
        return base + "_" + i;
    }

    /** Khóa hợp lệ: bắt đầu bằng chữ hoặc "_", chỉ gồm chữ, số, "_", tối đa 64 ký tự. */
    public static boolean isValidKey(String key) {
        return key != null && key.matches("[A-Za-z_][A-Za-z0-9_]{0,63}");
    }
}
