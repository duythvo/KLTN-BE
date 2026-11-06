package fit.iuh.innovation.util;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.*;

import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Utility class to scan .docx templates for placeholders.
 * Supports two placeholder syntaxes:
 * <ul>
 *   <li>Curly braces: {{fieldKey}}</li>
 *   <li>Square brackets: [fieldKey]</li>
 * </ul>
 * <p>
 * Scans paragraphs, tables, headers, and footers. Deduplicates by cleaned key.
 */
@Slf4j
public class DocxPlaceholderScanner {

    /** Pattern for {{placeholder}} syntax */
    private static final Pattern CURLY_PATTERN = Pattern.compile("\\{\\{([^}]+)}}");

    /** Pattern for ${placeholder} syntax */
    private static final Pattern DOLLAR_CURLY_PATTERN = Pattern.compile("\\$\\{([^}]+)}");

    /** Pattern for [placeholder] syntax — avoids matching empty brackets */
    private static final Pattern BRACKET_PATTERN = Pattern.compile("\\[([^\\[\\]]+)]");

    /**
     * Scan a .docx file for placeholders and return a deduplicated list.
     *
     * @param inputStream InputStream of the .docx file
     * @return list of unique PlaceholderInfo objects
     */
    public static List<PlaceholderInfo> scan(InputStream inputStream) throws IOException {
        Map<String, PlaceholderInfo> found = new LinkedHashMap<>();

        try (XWPFDocument document = new XWPFDocument(inputStream)) {
            // Scan body paragraphs
            for (XWPFParagraph paragraph : document.getParagraphs()) {
                extractFromText(paragraph.getText(), "PARAGRAPH", found);
            }

            // Scan tables (including nested table cells)
            for (XWPFTable table : document.getTables()) {
                scanTableRecursive(table, found);
            }

            // Scan headers
            for (XWPFHeader header : document.getHeaderList()) {
                for (XWPFParagraph paragraph : header.getParagraphs()) {
                    extractFromText(paragraph.getText(), "HEADER", found);
                }
            }

            // Scan footers
            for (XWPFFooter footer : document.getFooterList()) {
                for (XWPFParagraph paragraph : footer.getParagraphs()) {
                    extractFromText(paragraph.getText(), "FOOTER", found);
                }
            }
        }

        log.info("Scanned template, found {} unique placeholders", found.size());
        return new ArrayList<>(found.values());
    }

    /**
     * Recursively scan a table and any nested tables for placeholders.
     */
    private static void scanTableRecursive(XWPFTable table, Map<String, PlaceholderInfo> found) {
        if (table == null) return;
        for (XWPFTableRow row : table.getRows()) {
            if (row == null) continue;
            for (XWPFTableCell cell : row.getTableCells()) {
                if (cell == null) continue;
                for (XWPFParagraph paragraph : cell.getParagraphs()) {
                    extractFromText(paragraph.getText(), "TABLE_CELL", found);
                }
                // Recursively check any nested tables inside this cell
                List<XWPFTable> nestedTables = cell.getTables();
                if (nestedTables != null && !nestedTables.isEmpty()) {
                    for (XWPFTable nestedTable : nestedTables) {
                        scanTableRecursive(nestedTable, found);
                    }
                }
            }
        }
    }

    /**
     * Extract placeholders from a text string using supported pattern syntaxes.
     */
    private static void extractFromText(String text, String contextType, Map<String, PlaceholderInfo> found) {
        if (text == null || text.isBlank()) return;

        // 1. Try curly braces: {{key}}
        Matcher curlyMatcher = CURLY_PATTERN.matcher(text);
        while (curlyMatcher.find()) {
            String rawPlaceholder = curlyMatcher.group(0); // e.g. "{{ideaName}}"
            String cleanKey = curlyMatcher.group(1).trim(); // e.g. "ideaName"
            addPlaceholder(found, rawPlaceholder, cleanKey, "CURLY_BRACES", contextType);
        }

        // 2. Try dollar curly braces: ${key}
        Matcher dollarCurlyMatcher = DOLLAR_CURLY_PATTERN.matcher(text);
        while (dollarCurlyMatcher.find()) {
            String rawPlaceholder = dollarCurlyMatcher.group(0); // e.g. "${ideaName}"
            String cleanKey = dollarCurlyMatcher.group(1).trim(); // e.g. "ideaName"
            String normalizedKey = normalizeKey(cleanKey);
            if (!found.containsKey(normalizedKey)) {
                addPlaceholder(found, rawPlaceholder, cleanKey, "DOLLAR_CURLY", contextType);
            }
        }

        // 3. Try square brackets: [key]
        Matcher bracketMatcher = BRACKET_PATTERN.matcher(text);
        while (bracketMatcher.find()) {
            String rawPlaceholder = bracketMatcher.group(0); // e.g. "[Tên sáng kiến]"
            String cleanKey = bracketMatcher.group(1).trim(); // e.g. "Tên sáng kiến"
            String normalizedKey = normalizeKey(cleanKey);
            if (!found.containsKey(normalizedKey)) {
                addPlaceholder(found, rawPlaceholder, cleanKey, "SQUARE_BRACKETS", contextType);
            }
        }
    }

    private static void addPlaceholder(Map<String, PlaceholderInfo> found,
                                        String rawPlaceholder, String cleanKey,
                                        String syntax, String contextType) {
        String normalizedKey = normalizeKey(cleanKey);
        if (!found.containsKey(normalizedKey)) {
            found.put(normalizedKey, PlaceholderInfo.builder()
                    .rawPlaceholder(rawPlaceholder)
                    .cleanKey(cleanKey)
                    .suggestedFieldKey(normalizedKey)
                    .syntax(syntax)
                    .contextType(contextType)
                    .build());
        }
    }

    /**
     * Normalize a placeholder key for use as a field key.
     * Converts Vietnamese text to camelCase-friendly key.
     * Examples:
     * "ideaName" → "ideaName"
     * "Tên sáng kiến" → "tenSangKien" (simplified: uses as-is with spaces removed)
     * "Kính gửi" → "kinhGui"
     */
    private static String normalizeKey(String key) {
        // If already camelCase/snake_case (no spaces, ASCII), use as-is
        if (key.matches("^[a-zA-Z_][a-zA-Z0-9_]*$")) {
            return key;
        }

        // For Vietnamese text or text with spaces — create a simplified key
        // Remove diacritics and convert to camelCase
        String normalized = removeDiacritics(key.trim());
        String[] words = normalized.split("\\s+");
        if (words.length == 0) return key;

        StringBuilder sb = new StringBuilder(words[0].toLowerCase());
        for (int i = 1; i < words.length; i++) {
            if (!words[i].isEmpty()) {
                sb.append(Character.toUpperCase(words[i].charAt(0)));
                if (words[i].length() > 1) {
                    sb.append(words[i].substring(1).toLowerCase());
                }
            }
        }
        return sb.toString();
    }

    /**
     * Basic Vietnamese diacritics removal.
     * Converts accented characters to their ASCII equivalents.
     */
    private static String removeDiacritics(String str) {
        String result = str;
        result = result.replaceAll("[àáạảãâầấậẩẫăằắặẳẵ]", "a");
        result = result.replaceAll("[ÀÁẠẢÃÂẦẤẬẨẪĂẰẮẶẲẴ]", "A");
        result = result.replaceAll("[èéẹẻẽêềếệểễ]", "e");
        result = result.replaceAll("[ÈÉẸẺẼÊỀẾỆỂỄ]", "E");
        result = result.replaceAll("[ìíịỉĩ]", "i");
        result = result.replaceAll("[ÌÍỊỈĨ]", "I");
        result = result.replaceAll("[òóọỏõôồốộổỗơờớợởỡ]", "o");
        result = result.replaceAll("[ÒÓỌỎÕÔỒỐỘỔỖƠỜỚỢỞỠ]", "O");
        result = result.replaceAll("[ùúụủũưừứựửữ]", "u");
        result = result.replaceAll("[ÙÚỤỦŨƯỪỨỰỬỮ]", "U");
        result = result.replaceAll("[ỳýỵỷỹ]", "y");
        result = result.replaceAll("[ỲÝỴỶỸ]", "Y");
        result = result.replaceAll("[đ]", "d");
        result = result.replaceAll("[Đ]", "D");
        // Remove any remaining non-alphanumeric characters except spaces
        result = result.replaceAll("[^a-zA-Z0-9\\s]", "");
        return result;
    }

    /**
     * Information about a detected placeholder in the template.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PlaceholderInfo {
        /** The raw placeholder text as found in the document (e.g. "{{ideaName}}" or "[Tên sáng kiến]") */
        private String rawPlaceholder;

        /** The cleaned key extracted from inside the delimiters (e.g. "ideaName" or "Tên sáng kiến") */
        private String cleanKey;

        /** Normalized field key suggestion (camelCase, ASCII) */
        private String suggestedFieldKey;

        /** Detected syntax: "CURLY_BRACES" or "SQUARE_BRACKETS" */
        private String syntax;

        /** Where the placeholder was found: "PARAGRAPH", "TABLE_CELL", "HEADER", "FOOTER" */
        private String contextType;
    }
}
