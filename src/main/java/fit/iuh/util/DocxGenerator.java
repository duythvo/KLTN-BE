package fit.iuh.util;

import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.*;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Utility to generate a filled .docx document by replacing placeholders.
 * Supports scalar values (String) and table values (List of Maps).
 */
@Slf4j
public class DocxGenerator {

    private static final Pattern DOLLAR_CURLY_PATTERN = Pattern.compile("\\$\\{([^}]+)}");
    private static final Pattern CURLY_PATTERN = Pattern.compile("\\{\\{([^}]+)}}");
    private static final Pattern BRACKET_PATTERN = Pattern.compile("\\[([^\\[\\]]+)]");

    public static void generate(InputStream templateStream, OutputStream out, Map<String, Object> data, Map<String, fit.iuh.entity.FormField> fieldMapping) throws Exception {
        try (XWPFDocument doc = new XWPFDocument(templateStream)) {
            processDocument(doc, data, fieldMapping);
            doc.write(out);
        }
    }

    public static void processDocument(XWPFDocument doc, Map<String, Object> data, Map<String, fit.iuh.entity.FormField> fieldMapping) {
        if (doc == null || data == null) return;
        
        // Process body paragraphs
        processParagraphs(doc.getParagraphs(), doc, data, fieldMapping);

        // Process tables
        for (XWPFTable table : doc.getTables()) {
            for (XWPFTableRow row : table.getRows()) {
                for (XWPFTableCell cell : row.getTableCells()) {
                    processParagraphs(cell.getParagraphs(), null, data, fieldMapping);
                }
            }
        }

        // Process headers
        for (XWPFHeader header : doc.getHeaderList()) {
            processParagraphs(header.getParagraphs(), null, data, fieldMapping);
        }

        // Process footers
        for (XWPFFooter footer : doc.getFooterList()) {
            processParagraphs(footer.getParagraphs(), null, data, fieldMapping);
        }
    }


    private static void processParagraphs(List<XWPFParagraph> paragraphs, XWPFDocument doc, Map<String, Object> data, Map<String, fit.iuh.entity.FormField> fieldMapping) {
        // Iterate backwards because we might remove paragraphs or insert tables
        for (int i = paragraphs.size() - 1; i >= 0; i--) {
            XWPFParagraph p = paragraphs.get(i);
            String text = p.getText();
            if (text == null || text.isBlank()) continue;

            // Merge runs to simplify regex matching (MS Word often splits {{key}} across multiple runs)
            mergeRuns(p);

            boolean replacedTable = false;

            // Find all placeholders in this paragraph (copy list to avoid CME)
            List<XWPFRun> originalRuns = new java.util.ArrayList<>(p.getRuns());
            for (XWPFRun run : originalRuns) {
                String runText = run.getText(0);
                if (runText == null) continue;

                // Check Dollar Curly ${key}
                Matcher dollarCurly = DOLLAR_CURLY_PATTERN.matcher(runText);
                runText = replaceOrInject(dollarCurly, runText, doc, p, run, data, fieldMapping);

                // Check Curly {{key}}
                Matcher curly = CURLY_PATTERN.matcher(runText);
                runText = replaceOrInject(curly, runText, doc, p, run, data, fieldMapping);

                // Check Bracket [key]
                Matcher bracket = BRACKET_PATTERN.matcher(runText);
                runText = replaceOrInject(bracket, runText, doc, p, run, data, fieldMapping);


                // If runText became special token indicating a table was injected, mark it
                if (runText.equals("__TABLE_INJECTED__")) {
                    replacedTable = true;
                    break;
                }
                
                run.setText(runText, 0);
            }

            if (replacedTable && doc != null) {
                // If a table was injected to replace this paragraph, remove the paragraph
                doc.removeBodyElement(doc.getPosOfParagraph(p));
            }
        }
    }

    private static String replaceOrInject(Matcher matcher, String text, XWPFDocument doc, XWPFParagraph p, XWPFRun run, Map<String, Object> data, Map<String, fit.iuh.entity.FormField> fieldMapping) {
        StringBuffer sb = new StringBuffer();
        boolean matched = false;
        boolean injectedTable = false;

        while (matcher.find()) {
            matched = true;
            String rawKey = matcher.group(1).trim();
            // Map raw key from template
            fit.iuh.entity.FormField field = null;
            String fieldKey = rawKey;
            
            for (Map.Entry<String, fit.iuh.entity.FormField> entry : fieldMapping.entrySet()) {
                if (entry.getKey().equals(rawKey)) {
                    field = entry.getValue();
                    fieldKey = field.getFieldKey();
                    break;
                }
            }
            
            if (field == null && fieldMapping.containsKey(rawKey)) {
                field = fieldMapping.get(rawKey);
            }

            Object value = data.get(fieldKey);

            if (value instanceof List<?> listValue) {
                // It's a table data
                if (doc != null) {
                    injectTable(doc, p, listValue);
                    injectedTable = true;
                }
                matcher.appendReplacement(sb, "");
            } else if (field != null && "IMAGE".equals(field.getFieldType().name()) && value != null && value.toString().startsWith("data:image")) {
                // Handle base64 image
                try {
                    String base64 = value.toString().split(",")[1];
                    byte[] imageBytes = java.util.Base64.getDecoder().decode(base64);
                    int width = 100;
                    int height = 100;
                    if (field.getOptions() != null) {
                        try {
                            com.fasterxml.jackson.databind.JsonNode options = new com.fasterxml.jackson.databind.ObjectMapper().readTree(field.getOptions());
                            if (options.has("width")) width = options.get("width").asInt();
                            if (options.has("height")) height = options.get("height").asInt();
                        } catch (Exception e) {}
                    }
                    
                    try (java.io.ByteArrayInputStream bis = new java.io.ByteArrayInputStream(imageBytes)) {
                        run.addPicture(bis, XWPFDocument.PICTURE_TYPE_PNG, "image.png", org.apache.poi.util.Units.toEMU(width), org.apache.poi.util.Units.toEMU(height));
                    }
                    matcher.appendReplacement(sb, "");
                } catch (Exception e) {
                    log.error("Failed to insert image", e);
                    matcher.appendReplacement(sb, "");
                }
            } else {
                // Scalar value
                String strValue = value != null ? value.toString() : "";
                matcher.appendReplacement(sb, Matcher.quoteReplacement(strValue));
            }
        }
        matcher.appendTail(sb);

        if (injectedTable) {
            return "__TABLE_INJECTED__";
        }
        return matched ? sb.toString() : text;
    }

    private static void injectTable(XWPFDocument doc, XWPFParagraph insertAfter, List<?> listValue) {
        if (listValue.isEmpty()) return;

        // Create table after the paragraph
        org.apache.xmlbeans.XmlCursor cursor = insertAfter.getCTP().newCursor();
        XWPFTable table = doc.insertNewTbl(cursor);

        // We assume listValue is List<Map<String, Object>>
        if (!(listValue.get(0) instanceof Map)) return;

        List<Map<String, Object>> rows = (List<Map<String, Object>>) listValue;
        
        // Extract headers from the first row's keys
        Map<String, Object> firstRow = rows.get(0);
        String[] headers = firstRow.keySet().toArray(new String[0]);

        // Create header row
        XWPFTableRow headerRow = table.getRow(0);
        if (headerRow == null) headerRow = table.createRow();
        
        for (int i = 0; i < headers.length; i++) {
            XWPFTableCell cell = (i == 0) ? headerRow.getCell(0) : headerRow.createCell();
            if (cell == null) cell = headerRow.createCell();
            cell.setText(headers[i]);
            // Style header (bold)
            if (cell.getParagraphs().size() > 0) {
                XWPFRun run = cell.getParagraphs().get(0).getRuns().get(0);
                if(run != null) run.setBold(true);
            }
        }

        // Create data rows
        for (Map<String, Object> rowData : rows) {
            XWPFTableRow tr = table.createRow();
            for (int i = 0; i < headers.length; i++) {
                XWPFTableCell cell = tr.getCell(i);
                if (cell == null) cell = tr.createCell();
                Object val = rowData.get(headers[i]);
                cell.setText(val != null ? val.toString() : "");
            }
        }
    }

    /**
     * Merges all text in a paragraph into the first run and removes the rest.
     * This makes regex matching robust against MS Word splitting text.
     */
    private static void mergeRuns(XWPFParagraph p) {
        List<XWPFRun> runs = p.getRuns();
        if (runs.size() <= 1) return;

        StringBuilder fullText = new StringBuilder();
        for (XWPFRun run : runs) {
            String txt = run.getText(0);
            if (txt != null) {
                fullText.append(txt);
            }
        }

        // Set all text to the first run
        XWPFRun firstRun = runs.get(0);
        firstRun.setText(fullText.toString(), 0);

        // Remove the remaining runs
        for (int i = runs.size() - 1; i > 0; i--) {
            p.removeRun(i);
        }
    }
}
