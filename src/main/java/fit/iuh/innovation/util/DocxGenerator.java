package fit.iuh.innovation.util;

import fit.iuh.innovation.entity.TemplateField;
import fit.iuh.innovation.entity.enums.TemplateFieldDataType;
import fit.iuh.shared.service.storage.FileStorageService;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.*;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTFonts;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTRPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTrPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcPr;
import org.openxmlformats.schemas.drawingml.x2006.wordprocessingDrawing.CTAnchor;
import org.openxmlformats.schemas.drawingml.x2006.wordprocessingDrawing.CTInline;
import org.openxmlformats.schemas.drawingml.x2006.wordprocessingDrawing.STRelFromH;
import org.openxmlformats.schemas.drawingml.x2006.wordprocessingDrawing.STRelFromV;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTDrawing;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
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

    public static void generate(InputStream templateStream, OutputStream out, Map<String, Object> data, Map<String, fit.iuh.innovation.entity.FormField> fieldMapping) throws Exception {
        try (XWPFDocument doc = new XWPFDocument(templateStream)) {
            processDocument(doc, data, fieldMapping);
            doc.write(out);
        }
    }

    public static boolean isImageLikeValue(Object val) {
        if (val == null) return false;
        if (val instanceof byte[]) return true;
        String s = val.toString().trim();
        if (s.startsWith("data:image/") || s.startsWith("signatures/") || s.contains("/signatures/")) return true;
        String lower = s.toLowerCase();
        return (lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp") || lower.endsWith(".gif"))
                && (lower.contains("signature") || lower.contains("chu_ky") || lower.contains("upload") || lower.contains("sig") || lower.contains("signatures"));
    }

    public static void ensureTableSeparation(XWPFDocument doc) {
        if (doc == null) return;
        List<IBodyElement> body = doc.getBodyElements();
        if (!body.isEmpty()) {
            IBodyElement last = body.get(body.size() - 1);
            if (last instanceof XWPFTable) {
                // In MS Word OpenXML, adjacent tables without a separating paragraph are merged together.
                // Insert a paragraph between them so they stay as distinct, uncorrupted tables.
                XWPFParagraph sepP = doc.createParagraph();
                sepP.setSpacingBefore(120);
                sepP.setSpacingAfter(120);
                sepP.setSpacingBetween(1.15, LineSpacingRule.AUTO);
            }
        }
    }

    public static void processDocument(XWPFDocument doc, Map<String, Object> data, Map<String, fit.iuh.innovation.entity.FormField> fieldMapping) {
        processDocument(doc, data, fieldMapping, null);
    }

    public static void processDocument(XWPFDocument doc, Map<String, Object> data, Map<String, fit.iuh.innovation.entity.FormField> fieldMapping, FileStorageService fileStorageService) {
        if (doc == null || data == null) return;
        cleanDocumentParagraphWhitespace(doc);
        
        // Process body paragraphs
        processParagraphs(doc.getParagraphs(), doc, data, fieldMapping, fileStorageService);

        // Process tables
        for (XWPFTable table : doc.getTables()) {
            for (XWPFTableRow row : table.getRows()) {
                for (XWPFTableCell cell : row.getTableCells()) {
                    processParagraphs(cell.getParagraphs(), null, data, fieldMapping, fileStorageService);
                }
            }
        }

        // Process headers
        for (XWPFHeader header : doc.getHeaderList()) {
            processParagraphs(header.getParagraphs(), null, data, fieldMapping, fileStorageService);
        }

        // Process footers
        for (XWPFFooter footer : doc.getFooterList()) {
            processParagraphs(footer.getParagraphs(), null, data, fieldMapping, fileStorageService);
        }

        cleanDocumentParagraphWhitespace(doc);
    }


    private static void processParagraphs(List<XWPFParagraph> paragraphs, XWPFDocument doc, Map<String, Object> data, Map<String, fit.iuh.innovation.entity.FormField> fieldMapping, FileStorageService fileStorageService) {
        // Iterate backwards because we might remove paragraphs or insert tables
        for (int i = paragraphs.size() - 1; i >= 0; i--) {
            XWPFParagraph p = paragraphs.get(i);
            String text = p.getText();
            if (text == null || text.isBlank()) continue;

            // Only process paragraphs that actually contain placeholder tokens
            boolean hasPlaceholder = DOLLAR_CURLY_PATTERN.matcher(text).find()
                    || CURLY_PATTERN.matcher(text).find()
                    || BRACKET_PATTERN.matcher(text).find();
            if (!hasPlaceholder) {
                continue; // Do NOT touch paragraphs that don't need placeholder replacement, keeping runs and fonts 100% intact!
            }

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
                runText = replaceOrInject(dollarCurly, runText, doc, p, run, data, fieldMapping, fileStorageService);

                // Check Curly {{key}}
                Matcher curly = CURLY_PATTERN.matcher(runText);
                runText = replaceOrInject(curly, runText, doc, p, run, data, fieldMapping, fileStorageService);

                // Check Bracket [key]
                Matcher bracket = BRACKET_PATTERN.matcher(runText);
                runText = replaceOrInject(bracket, runText, doc, p, run, data, fieldMapping, fileStorageService);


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

    private static String replaceOrInject(Matcher matcher, String text, XWPFDocument doc, XWPFParagraph p, XWPFRun run, Map<String, Object> data, Map<String, fit.iuh.innovation.entity.FormField> fieldMapping, FileStorageService fileStorageService) {
        StringBuffer sb = new StringBuffer();
        boolean matched = false;
        boolean injectedTable = false;

        while (matcher.find()) {
            matched = true;
            String rawKey = matcher.group(1).trim();
            // Map raw key from template
            fit.iuh.innovation.entity.FormField field = null;
            String fieldKey = rawKey;
            
            for (Map.Entry<String, fit.iuh.innovation.entity.FormField> entry : fieldMapping.entrySet()) {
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
            } else if ((field != null && "IMAGE".equals(field.getFieldType().name())) || isImageLikeValue(value)) {
                byte[] imageBytes = extractImageBytes(value, fileStorageService);
                if (imageBytes != null && imageBytes.length > 0) {
                    try {
                        imageBytes = ensureSupportedPictureBytes(imageBytes);
                        int width = 194;
                        int height = 124;
                        if (field != null && field.getOptions() != null) {
                            try {
                                tools.jackson.databind.JsonNode options = new tools.jackson.databind.json.JsonMapper().readTree(field.getOptions());
                                if (options.has("width")) width = options.get("width").asInt();
                                if (options.has("height")) height = options.get("height").asInt();
                            } catch (Exception ignored) {}
                        }
                        int picType = detectPictureType(imageBytes);
                        try (java.io.ByteArrayInputStream bis = new java.io.ByteArrayInputStream(imageBytes)) {
                            run.addPicture(bis, picType, "image." + getPictureExtension(picType), org.apache.poi.util.Units.toEMU(width), org.apache.poi.util.Units.toEMU(height));
                        }
                    } catch (Exception e) {
                        log.error("Failed to insert image", e);
                    }
                }
                matcher.appendReplacement(sb, "");
            } else {
                // Scalar value: never output raw image/signature storage paths as text!
                String strValue = value != null ? value.toString() : "";
                if (isImageLikeValue(strValue)) {
                    matcher.appendReplacement(sb, "");
                } else {
                    matcher.appendReplacement(sb, Matcher.quoteReplacement(strValue));
                }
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
                if (run != null) {
                    run.setBold(true);
                    applyRunFont(run, "Times New Roman", 13.0);
                }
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
                if (cell.getParagraphs().size() > 0 && cell.getParagraphs().get(0).getRuns().size() > 0) {
                    XWPFRun run = cell.getParagraphs().get(0).getRuns().get(0);
                    applyRunFont(run, "Times New Roman", 13.0);
                }
            }
        }
    }

    private static void applyRunFont(XWPFRun run, String fontName, Double fontSize) {
        if (run == null) return;
        String f = (fontName != null && !fontName.isBlank()) ? fontName : "Times New Roman";
        run.setFontFamily(f);
        double size = (fontSize != null && fontSize > 0) ? fontSize : 13.0;
        run.setFontSize(size);
        org.openxmlformats.schemas.wordprocessingml.x2006.main.CTRPr rPr =
                run.getCTR().isSetRPr() ? run.getCTR().getRPr() : run.getCTR().addNewRPr();
        org.openxmlformats.schemas.wordprocessingml.x2006.main.CTFonts rFonts =
                rPr.sizeOfRFontsArray() > 0 ? rPr.getRFontsArray(0) : rPr.addNewRFonts();
        rFonts.setAscii(f);
        rFonts.setHAnsi(f);
        rFonts.setCs(f);
        rFonts.setEastAsia(f);
    }

    /**
     * Merges all text in a paragraph into the first run and removes the rest.
     * This makes regex matching robust against MS Word splitting text.
     */
    private static void mergeRuns(XWPFParagraph p) {
        List<XWPFRun> runs = p.getRuns();
        if (runs.size() <= 1) return;

        StringBuilder fullText = new StringBuilder();
        String detectedFont = null;
        Double detectedFontSize = null;
        String detectedColor = null;
        Boolean detectedBold = null;
        Boolean detectedItalic = null;
        UnderlinePatterns detectedUnderline = null;
        String detectedHighlight = null;

        for (XWPFRun run : runs) {
            String txt = run.getText(0);
            if (txt != null) {
                fullText.append(txt);
            }
            if (detectedFont == null && run.getFontFamily() != null && !run.getFontFamily().isEmpty()) {
                detectedFont = run.getFontFamily();
            }
            if (detectedFontSize == null && run.getFontSizeAsDouble() != null && run.getFontSizeAsDouble() > 0) {
                detectedFontSize = run.getFontSizeAsDouble();
            }
            if (detectedColor == null && run.getColor() != null && !run.getColor().isBlank() && !run.getColor().equalsIgnoreCase("auto")) {
                detectedColor = run.getColor();
            }
            if (detectedBold == null && run.isBold()) {
                detectedBold = true;
            }
            if (detectedItalic == null && run.isItalic()) {
                detectedItalic = true;
            }
            if (detectedUnderline == null && run.getUnderline() != null && run.getUnderline() != UnderlinePatterns.NONE) {
                detectedUnderline = run.getUnderline();
            }
            if (detectedHighlight == null && run.getTextHighlightColor() != null) {
                detectedHighlight = run.getTextHighlightColor().toString().toLowerCase();
            }
        }

        if (detectedFont == null || detectedFont.isEmpty()) {
            detectedFont = "Times New Roman";
        }
        if (detectedFontSize == null || detectedFontSize <= 0) {
            detectedFontSize = 13.0;
        }

        // Set all text to the first run
        XWPFRun firstRun = runs.get(0);
        firstRun.setText(fullText.toString(), 0);
        if (detectedColor != null) {
            try { firstRun.setColor(detectedColor); } catch (Exception ignored) {}
        }
        if (detectedBold != null && detectedBold) {
            firstRun.setBold(true);
        }
        if (detectedItalic != null && detectedItalic) {
            firstRun.setItalic(true);
        }
        if (detectedUnderline != null) {
            firstRun.setUnderline(detectedUnderline);
        }
        if (detectedHighlight != null) {
            try { firstRun.setTextHighlightColor(detectedHighlight); } catch (Exception ignored) {}
        }
        applyRunFont(firstRun, detectedFont, detectedFontSize);

        // Remove the remaining runs
        for (int i = runs.size() - 1; i > 0; i--) {
            p.removeRun(i);
        }
    }

    public static void clearRunHighlight(XWPFRun r) {
        if (r == null) return;
        try {
            r.setTextHighlightColor("none");
        } catch (Exception ignored) {}
    }

    public static class RunStyle {
        public CTRPr rPrCopy;
        public String font;
        public Double fontSize;
        public Boolean bold;
        public Boolean italic;
        public String color;
        public UnderlinePatterns underline;
        public String highlight;

        public static RunStyle from(XWPFRun run, XWPFParagraph paragraph) {
            RunStyle s = new RunStyle();
            if (run != null) {
                try {
                    if (run.getCTR() != null && run.getCTR().isSetRPr()) {
                        s.rPrCopy = (CTRPr) run.getCTR().getRPr().copy();
                    }
                    s.font = run.getFontFamily();
                    s.fontSize = run.getFontSizeAsDouble();
                    s.bold = run.isBold();
                    s.italic = run.isItalic();
                    s.color = run.getColor();
                    s.underline = run.getUnderline();
                    if (run.getTextHighlightColor() != null) {
                        s.highlight = run.getTextHighlightColor().toString().toLowerCase();
                    }
                } catch (Exception ignored) {
                    // Node may be orphaned; safely ignore and fallback
                }
            }
            if ((s.font == null || s.font.isBlank()) && paragraph != null) {
                try {
                    for (XWPFRun r : paragraph.getRuns()) {
                        if (r != null && r.getFontFamily() != null && !r.getFontFamily().isBlank()) {
                            s.font = r.getFontFamily();
                            break;
                        }
                    }
                } catch (Exception ignored) {}
            }
            if (s.font == null || s.font.isBlank()) {
                s.font = "Times New Roman";
            }
            if ((s.fontSize == null || s.fontSize <= 0) && paragraph != null) {
                try {
                    for (XWPFRun r : paragraph.getRuns()) {
                        if (r != null && r.getFontSizeAsDouble() != null && r.getFontSizeAsDouble() > 0) {
                            s.fontSize = r.getFontSizeAsDouble();
                            break;
                        }
                    }
                } catch (Exception ignored) {}
            }
            if (s.fontSize == null || s.fontSize < 12.0) {
                s.fontSize = 13.0;
            }
            return s;
        }

        public void applyTo(XWPFRun targetRun) {
            if (targetRun == null) return;
            if (rPrCopy != null) {
                try {
                    targetRun.getCTR().setRPr((CTRPr) rPrCopy.copy());
                } catch (Exception ignored) {}
            }
            if (bold != null) targetRun.setBold(bold);
            if (italic != null) targetRun.setItalic(italic);
            if (color != null && !color.isBlank() && !color.equalsIgnoreCase("auto")) {
                try {
                    targetRun.setColor(color);
                } catch (Exception ignored) {}
            }
            if (underline != null && underline != UnderlinePatterns.NONE) {
                targetRun.setUnderline(underline);
            }
            if (highlight != null && !highlight.isBlank()) {
                try {
                    targetRun.setTextHighlightColor(highlight);
                } catch (Exception ignored) {}
            }
            applyRunFont(targetRun, font, fontSize);
        }
    }

    public static void applyRunFontFormatting(XWPFRun targetRun, XWPFRun sourceRun, XWPFParagraph paragraph) {
        if (targetRun == null) return;
        RunStyle style = RunStyle.from(sourceRun, paragraph);
        style.applyTo(targetRun);
    }

    public static void applyFieldsToDoc(XWPFDocument doc, List<TemplateField> allFields, Map<String, Object> data, FileStorageService fileStorageService) {
        if (doc == null || allFields == null || allFields.isEmpty() || data == null) return;
        // Saved v1 indices and character offsets address the input document. Removing
        // paragraphs or trimming runs before filling changes those addresses. Cleanup
        // already runs below, after every field has been resolved.

        Map<String, Object> dataCopy = new HashMap<>(data);

        // 1. Process explicit TABLE-level fields
        for (TemplateField field : allFields) {
            if (field.getDataType() == TemplateFieldDataType.TABLE) {
                applyTableFieldToDoc(doc, field, dataCopy);
            }
        }

        // 2. Process multi-row data for tables with column variables (e.g. from Excel imports)
        applyMultiRowTablesToDoc(doc, allFields, dataCopy);

        // 3. Process scalar fields in REVERSE OFFSET order (Findings C1, C2, D1)
        List<TemplateField> scalarFields = allFields.stream()
                .filter(f -> f.getDataType() != TemplateFieldDataType.TABLE)
                .sorted((a, b) -> {
                    int tComp = Integer.compare(b.getTableIndex() != null ? b.getTableIndex() : -1,
                                                a.getTableIndex() != null ? a.getTableIndex() : -1);
                    if (tComp != 0) return tComp;

                    int rComp = Integer.compare(b.getTableRowIndex() != null ? b.getTableRowIndex() : -1,
                                                a.getTableRowIndex() != null ? a.getTableRowIndex() : -1);
                    if (rComp != 0) return rComp;

                    int pComp = Integer.compare(b.getParagraphIndex(), a.getParagraphIndex());
                    if (pComp != 0) return pComp;

                    int runComp = Integer.compare(b.getRunIndex(), a.getRunIndex());
                    if (runComp != 0) return runComp;

                    return Integer.compare(b.getStartOffset(), a.getStartOffset());
                })
                .toList();

        for (TemplateField field : scalarFields) {
            Object rawValue = lookupValue(dataCopy, field.getFieldKey());
            if (rawValue == null && field.getLabel() != null) {
                rawValue = lookupValue(dataCopy, field.getLabel());
            }

            // Find target paragraph accurately using shared DocxTextIndexer
            XWPFParagraph targetPara = DocxTextIndexer.findParagraph(doc, field);

            if (targetPara != null) {
                String token1 = "[" + field.getFieldKey() + "]";
                String token2 = "{{" + field.getFieldKey() + "}}";
                String token3 = "${" + field.getFieldKey() + "}";
                String tokenLabel = (field.getLabel() != null && !field.getLabel().isBlank()) ? "[" + field.getLabel().trim() + "]" : null;

                String pText = targetPara.getText();
                String matchingToken = null;
                if (pText != null) {
                    if (pText.contains(token1)) matchingToken = token1;
                    else if (pText.contains(token2)) matchingToken = token2;
                    else if (pText.contains(token3)) matchingToken = token3;
                    else if (tokenLabel != null && pText.contains(tokenLabel)) matchingToken = tokenLabel;
                }

                if (field.getDataType() == TemplateFieldDataType.IMAGE || isImageLikeValue(rawValue)) {
                    applyImageFieldToDoc(doc, field, dataCopy, fileStorageService);
                } else if (field.getDataType() == TemplateFieldDataType.FILE) {
                    applyFileFieldToDoc(doc, targetPara, field, rawValue);
                } else {
                    String formattedVal = DocxTextIndexer.formatFieldValue(field.getFieldKey(), rawValue, field.getDataType());
                    if (matchingToken != null) {
                        DocxTextIndexer.replaceTokenInParagraphRuns(targetPara, matchingToken, formattedVal);
                    } else if (rawValue != null || dataCopy.containsKey(field.getFieldKey())) {
                        boolean handled = false;
                        if (pText != null && (pText.contains("…") || pText.contains("..."))) {
                            handled = replaceDotsInParagraphRuns(targetPara, formattedVal);
                        }
                        if (!handled && pText != null && pText.contains(":") && canAppendAfterColon(targetPara, pText)) {
                            handled = appendValueAfterColonInParagraph(targetPara, formattedVal);
                        }
                        if (!handled) {
                            applyTextFieldToDoc(doc, field, dataCopy, fileStorageService);
                        }
                    }
                }
            } else {
                // Fallback for legacy fields without coordinates: replace token once
                boolean replaced = replaceFieldTokenEverywhere(doc, field, dataCopy, fileStorageService);
                if (!replaced && (dataCopy.containsKey(field.getFieldKey()) || lookupValue(dataCopy, field.getFieldKey()) != null)) {
                    applyTextFieldToDoc(doc, field, dataCopy, fileStorageService);
                }
            }
        }
        applyAcademicFormatting(doc);
        cleanDocumentParagraphWhitespace(doc);
    }

    public static boolean canAppendAfterColon(XWPFParagraph p, String pText) {
        if (pText == null || !pText.contains(":")) return false;
        if (p.getCTP().isSetPPr() && p.getCTP().getPPr().isSetNumPr()) return false;
        String style = p.getStyle();
        if (style != null && style.toLowerCase().contains("heading")) return false;
        String trimmed = pText.trim();
        if (trimmed.matches("^\\d+(\\.\\d+)*\\.?\\s+.*")) return false;
        if (trimmed.contains("(") && trimmed.contains(")") && trimmed.length() > 50) return false;
        int colonIdx = trimmed.indexOf(":");
        if (colonIdx > 60) return false;
        return true;
    }

    public static void applyFileFieldToDoc(XWPFDocument doc, XWPFParagraph targetPara, TemplateField field, Object rawValue) {
        if (targetPara == null || rawValue == null) return;
        String fileName = "Tệp đính kèm";
        String fileUrl = null;

        if (rawValue instanceof java.util.Map<?, ?> map) {
            if (map.containsKey("fileName")) fileName = String.valueOf(map.get("fileName"));
            else if (map.containsKey("name")) fileName = String.valueOf(map.get("name"));
            if (map.containsKey("fileUrl")) fileUrl = String.valueOf(map.get("fileUrl"));
            else if (map.containsKey("url")) fileUrl = String.valueOf(map.get("url"));
            else if (map.containsKey("fileKey")) fileUrl = String.valueOf(map.get("fileKey"));
        } else {
            String str = rawValue.toString().trim();
            if (str.startsWith("{") && str.endsWith("}")) {
                try {
                    tools.jackson.databind.JsonNode n = new tools.jackson.databind.ObjectMapper().readTree(str);
                    if (n.has("fileName")) fileName = n.get("fileName").asText();
                    else if (n.has("name")) fileName = n.get("name").asText();
                    if (n.has("fileUrl")) fileUrl = n.get("fileUrl").asText();
                    else if (n.has("fileKey")) fileUrl = n.get("fileKey").asText();
                } catch (Exception ignored) {
                    fileName = str;
                }
            } else {
                fileName = str;
                if (str.startsWith("http://") || str.startsWith("https://")) {
                    fileUrl = str;
                    int slash = str.lastIndexOf('/');
                    if (slash >= 0 && slash < str.length() - 1) {
                        fileName = str.substring(slash + 1);
                    }
                }
            }
        }

        String token1 = "[" + field.getFieldKey() + "]";
        String token2 = "{{" + field.getFieldKey() + "}}";
        String token3 = "${" + field.getFieldKey() + "}";
        String tokenLabel = (field.getLabel() != null && !field.getLabel().isBlank()) ? "[" + field.getLabel().trim() + "]" : null;

        for (XWPFRun r : targetPara.getRuns()) {
            String txt = r.text();
            if (txt != null) {
                String newTxt = txt.replace(token1, "").replace(token2, "").replace(token3, "");
                if (tokenLabel != null) newTxt = newTxt.replace(tokenLabel, "");
                if (!newTxt.equals(txt)) {
                    r.setText(newTxt, 0);
                }
            }
        }

        if (fileUrl != null && !fileUrl.isBlank()) {
            try {
                org.apache.poi.xwpf.usermodel.XWPFHyperlinkRun linkRun = targetPara.createHyperlinkRun(fileUrl);
                linkRun.setText("📎 " + fileName + " (Nhấn để mở tệp đính kèm)");
                linkRun.setColor("0563C1");
                linkRun.setUnderline(org.apache.poi.xwpf.usermodel.UnderlinePatterns.SINGLE);
                linkRun.setFontFamily("Times New Roman");
                linkRun.setFontSize(13.0);
                return;
            } catch (Exception e) {
                log.warn("Could not create hyperlink run for file {}: {}", field.getFieldKey(), e.getMessage());
            }
        }

        XWPFRun run = targetPara.createRun();
        run.setText("📎 " + fileName + (fileUrl != null && !fileUrl.isBlank() ? " (" + fileUrl + ")" : ""));
        run.setFontFamily("Times New Roman");
        run.setFontSize(13.0);
        run.setColor("0563C1");
        run.setUnderline(org.apache.poi.xwpf.usermodel.UnderlinePatterns.SINGLE);
    }

    public static void applyAcademicFormatting(XWPFDocument doc) {
        if (doc == null) return;
        for (XWPFParagraph p : doc.getParagraphs()) {
            String pText = p.getText();
            if (pText == null || pText.trim().isEmpty()) {
                continue;
            }
            String trimmed = pText.trim();

            // Strip redundant numPr if paragraph text already contains hardcoded numbering prefix (e.g. "3.1. ", "4. ")
            if (trimmed.matches("^(?:\\d+\\.)+\\s+.*")) {
                if (p.getCTP() != null && p.getCTP().getPPr() != null && p.getCTP().getPPr().isSetNumPr()) {
                    p.getCTP().getPPr().unsetNumPr();
                }
            }

            if (trimmed.startsWith("Mẫu ") || trimmed.startsWith("Mau ")) {
                if (p.getAlignment() == null || p.getAlignment() == ParagraphAlignment.LEFT) {
                    p.setAlignment(ParagraphAlignment.RIGHT);
                }
                continue;
            }
            if (trimmed.contains("CỘNG HÒA XÃ HỘI CHỦ NGHĨA") || trimmed.contains("Độc lập - Tự do - Hạnh phúc")
                    || trimmed.contains("TRƯỜNG ĐẠI HỌC CÔNG NGHIỆP")) {
                if (p.getAlignment() == null || p.getAlignment() == ParagraphAlignment.LEFT) {
                    p.setAlignment(ParagraphAlignment.CENTER);
                }
                continue;
            }
            if (trimmed.equals(trimmed.toUpperCase()) && (trimmed.contains("BÁO CÁO") || trimmed.contains("ĐƠN ĐỀ NGHỊ") || trimmed.contains("BIÊN BẢN"))) {
                if (p.getAlignment() == null || p.getAlignment() == ParagraphAlignment.LEFT) {
                    p.setAlignment(ParagraphAlignment.CENTER);
                }
                continue;
            }
            if (trimmed.contains("Thành phố Hồ Chí Minh, ngày") || trimmed.contains("ngày ... tháng ... năm")) {
                if (p.getAlignment() == null || p.getAlignment() == ParagraphAlignment.LEFT) {
                    p.setAlignment(ParagraphAlignment.RIGHT);
                }
                continue;
            }

            boolean isLevel1Heading = trimmed.matches("^[1-9]\\.\\s+.*") && !trimmed.matches("^[1-9]\\.[0-9].*");
            boolean isLevel2Heading = trimmed.matches("^[1-9]\\.[0-9]+(\\.[0-9]+)*\\.?\\s+.*");

            if (isLevel1Heading || isLevel2Heading) {
                if (p.getAlignment() == null) {
                    p.setAlignment(ParagraphAlignment.LEFT);
                }
                continue;
            }

            // Body content paragraphs: Only default to justify if alignment was not explicitly configured
            if (p.getAlignment() == null) {
                p.setAlignment(ParagraphAlignment.BOTH);
            }

            // Ensure fallback font family & size for unstyled runs
            for (XWPFRun r : p.getRuns()) {
                String f = r.getFontFamily();
                if (f == null || f.isBlank()) {
                    r.setFontFamily("Times New Roman");
                }
                Double sz = r.getFontSizeAsDouble();
                if (sz == null || sz <= 0) {
                    r.setFontSize(13.0);
                }
            }
        }
    }

    public static void setSingleBorder(org.openxmlformats.schemas.wordprocessingml.x2006.main.CTBorder border) {
        if (border == null) return;
        border.setVal(org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.SINGLE);
        border.setSz(java.math.BigInteger.valueOf(4)); // 0.5 pt
        border.setSpace(java.math.BigInteger.ZERO);
        border.setColor("000000");
    }

    public static void ensureTableFullBorders(XWPFTable table) {
        // Fidelity rule (Finding B4): Preserve table properties and borders untouched.
        // Do not force black borders or override row 0 styling so borderless administrative layout tables remain intact.
    }

    public static boolean appendValueAfterColonInParagraph(XWPFParagraph para, String val) {
        if (para == null || val == null || val.isBlank()) return false;
        List<XWPFRun> runs = para.getRuns();
        if (runs.isEmpty()) {
            XWPFRun newRun = para.createRun();
            newRun.setText(val);
            applyRunFont(newRun, "Times New Roman", 13.0);
            return true;
        }

        XWPFRun lastRun = runs.get(runs.size() - 1);
        String lastText = DocxTextIndexer.getRunFullText(lastRun);
        String spacing = (lastText != null && (lastText.endsWith(" ") || lastText.endsWith("\u00A0"))) ? "" : " ";
        lastRun.setText((lastText != null ? lastText : "") + spacing + val, 0);
        return true;
    }

    public static boolean isLayoutTable(XWPFTable table) {
        if (table == null) return false;
        int rowCount = table.getRows().size();
        if (rowCount == 0) return true;
        int colCount = table.getRow(0).getTableCells().size();

        // 1. Table with 1-3 rows and <= 5 columns containing administrative keywords (header or signature)
        if (rowCount <= 3 && colCount <= 5) {
            String fullText = table.getText().toLowerCase();
            if (fullText.contains("đại học") || fullText.contains("cộng hòa") || fullText.contains("bộ công thương")
                    || fullText.contains("ban giám hiệu") || fullText.contains("hiệu trưởng")
                    || fullText.contains("trưởng đơn vị") || fullText.contains("người báo cáo")
                    || fullText.contains("nơi nhận") || fullText.contains("thủ trưởng")
                    || fullText.contains("tác giả") || fullText.contains("chủ tịch")
                    || fullText.contains("xác nhận") || fullText.contains("chủ trì")
                    || fullText.contains("thư ký") || fullText.contains("tổ trưởng")
                    || fullText.contains("công đoàn") || fullText.contains("thành viên")) {
                return true;
            }
        }
        return false;
    }

    public static boolean replaceDotsInParagraphRuns(XWPFParagraph para, String replacement) {
        if (para == null || replacement == null) return false;
        List<XWPFRun> runs = para.getRuns();
        if (runs.isEmpty()) return false;

        boolean replaced = false;
        for (int i = 0; i < runs.size(); i++) {
            XWPFRun r = runs.get(i);
            String t = DocxTextIndexer.getRunFullText(r);
            if (t == null) continue;

            if (!replaced && (t.contains("\u2026") || t.contains("...") || t.matches(".*\\.{2,}.*"))) {
                String val = replacement;
                if (!val.startsWith(" ") && i > 0) {
                    String prev = DocxTextIndexer.getRunFullText(runs.get(i - 1));
                    if (prev != null && prev.trim().endsWith(":")) {
                        val = " " + val;
                    }
                }
                String newText = t.replaceFirst("[\u2026]+|\\.{2,}", java.util.regex.Matcher.quoteReplacement(val));
                newText = newText.replaceAll("[\u2026]+|\\.{2,}", "");
                r.setText(newText, 0);
                replaced = true;
            } else if (replaced) {
                if (t.matches("^[\\s\\.\u2026]+$")) {
                    r.setText("", 0);
                } else if (t.contains("...") || t.contains("\u2026")) {
                    r.setText(t.replaceAll("[\u2026]+|\\.{2,}", ""), 0);
                }
            }
        }
        return replaced;
    }

    public static void cleanDocumentParagraphWhitespace(XWPFDocument doc) {
        if (doc == null) return;
        for (XWPFParagraph paragraph : doc.getParagraphs()) normalizeUnusedNumberingLeaders(paragraph);

        // 1. Remove unwanted table caption bars and collapse consecutive empty body paragraphs
        List<Integer> parasToRemove = new ArrayList<>();
        List<XWPFParagraph> paras = doc.getParagraphs();
        boolean prevWasEmpty = false;

        for (int i = 0; i < paras.size(); i++) {
            XWPFParagraph p = paras.get(i);
            String txt = null;
            try {
                txt = p.getText();
            } catch (Exception ignored) {
                continue;
            }

            boolean isCaptionBar = txt != null && (txt.contains("Bấm vào đây để lọc danh sách biến")
                    || txt.contains("lọc danh sách biến")
                    || (txt.contains("Bảng ") && txt.contains("cột × ") && txt.contains("dòng")));

            boolean hasDrawings = p.getRuns().stream().anyMatch(DocxGenerator::hasRunGraphics);
            boolean isEmpty = (txt == null || txt.trim().isEmpty()) && !hasDrawings;

            if (isCaptionBar || (isEmpty && prevWasEmpty)) {
                try {
                    int bodyPos = doc.getPosOfParagraph(p);
                    if (bodyPos >= 0) {
                        parasToRemove.add(bodyPos);
                    }
                } catch (Exception ignored) {}
            } else {
                if (isEmpty) {
                    prevWasEmpty = true;
                    // Reset excessive spacing on solitary empty paragraphs
                    p.setSpacingBefore(0);
                    p.setSpacingAfter(60);
                } else {
                    prevWasEmpty = false;
                    try {
                        cleanParagraphRunsWhitespace(p);
                    } catch (Exception ignored) {}
                }
            }
        }
        parasToRemove.sort(Collections.reverseOrder());
        for (int pos : parasToRemove) {
            try {
                doc.removeBodyElement(pos);
            } catch (Exception ignored) {}
        }

        // 2. Clean table cells: strip redundant empty paragraphs and excessive line breaks
        for (XWPFTable tbl : doc.getTables()) {
            for (XWPFTableRow row : tbl.getRows()) {
                for (XWPFTableCell cell : row.getTableCells()) {
                    List<XWPFParagraph> cellParas = cell.getParagraphs();
                    boolean hasContentInCell = cellParas.stream().anyMatch(cp ->
                            (cp.getText() != null && !cp.getText().trim().isEmpty())
                                    || cp.getRuns().stream().anyMatch(DocxGenerator::hasRunGraphics));

                    for (int cpi = cellParas.size() - 1; cpi >= 0; cpi--) {
                        XWPFParagraph cp = cellParas.get(cpi);
                        String cpText = cp.getText();
                        boolean cpEmpty = (cpText == null || cpText.trim().isEmpty())
                                && cp.getRuns().stream().noneMatch(DocxGenerator::hasRunGraphics);

                        if (cpEmpty && hasContentInCell && cellParas.size() > 1) {
                            cell.removeParagraph(cpi);
                            continue;
                        }

                        // Remove excessive <w:br/> inside cell runs
                        for (XWPFRun r : cp.getRuns()) {
                            var ctr = r.getCTR();
                            if (ctr != null && ctr.sizeOfBrArray() > 0) {
                                int keepBr = cpEmpty ? 1 : 0;
                                for (int b = ctr.sizeOfBrArray() - 1; b >= keepBr; b--) {
                                    ctr.removeBr(b);
                                }
                            }
                        }
                        cleanParagraphRunsWhitespace(cp);
                    }
                }
            }
        }
    }

    private static boolean hasRunGraphics(XWPFRun run) {
        return !run.getEmbeddedPictures().isEmpty() || run.getCTR().sizeOfPictArray() > 0
                || run.getCTR().sizeOfDrawingArray() > 0;
    }

    public static void cleanParagraphRunsWhitespace(XWPFParagraph p) {
        if (p == null || p.getRuns().isEmpty()) return;

        // Preserve intentional indentation in signature blocks and indented paragraphs
        String fullPText = null;
        try {
            fullPText = p.getText();
        } catch (Exception ignored) {}

        boolean preserveLeadingIndent = false;
        if (fullPText != null) {
            String norm = fullPText.toLowerCase();
            int leadSpaces = 0;
            while (leadSpaces < fullPText.length() && fullPText.charAt(leadSpaces) == ' ') {
                leadSpaces++;
            }
            if (leadSpaces >= 15 || norm.contains("tác giả") || norm.contains("ký và ghi rõ")
                    || norm.contains("ký, ghi rõ") || norm.contains("chủ trì") || norm.contains("thư ký")
                    || norm.contains("xác nhận của đơn vị") || norm.contains("người làm đơn")) {
                preserveLeadingIndent = true;
            }
        }

        List<XWPFRun> runs = p.getRuns();

        // 1. Strip leading whitespace (tabs, spaces, newlines) from the beginning of paragraph
        if (!preserveLeadingIndent) {
            for (int i = 0; i < runs.size(); i++) {
                XWPFRun r = runs.get(i);
                String txt = r.text();
                if (txt == null) txt = r.toString();
                if (txt == null || txt.isEmpty()) continue;

                String stripped = txt.replaceFirst("^[\\t\\r\\n ]+", "");
                if (stripped.isEmpty()) {
                    r.setText("", 0);
                } else {
                    if (!stripped.equals(txt)) {
                        r.setText(stripped, 0);
                    }
                    break;
                }
            }
        }

        // 2. Strip trailing whitespace (tabs, spaces, newlines) from the end of paragraph
        for (int i = runs.size() - 1; i >= 0; i--) {
            XWPFRun r = runs.get(i);
            String txt = r.text();
            if (txt == null) txt = r.toString();
            if (txt == null || txt.isEmpty()) continue;

            String stripped = txt.replaceFirst("[\\t\\r\\n ]+$", "");
            if (stripped.isEmpty()) {
                r.setText("", 0);
            } else {
                if (!stripped.equals(txt)) {
                    r.setText(stripped, 0);
                }
                break;
            }
        }
    }

    public static boolean replaceFieldTokenEverywhere(XWPFDocument doc, TemplateField field, Map<String, Object> data, FileStorageService fileStorageService) {
        String key = field.getFieldKey();
        if (key == null || key.isBlank()) return false;

        String token1 = "[" + key + "]";
        String token2 = "{{" + key + "}}";
        String token3 = "${" + key + "}";
        String tokenLabel = (field.getLabel() != null && !field.getLabel().isBlank()) ? "[" + field.getLabel().trim() + "]" : null;

        Object value = lookupValue(data, key);
        if (value == null && field.getLabel() != null && !field.getLabel().isBlank()) {
            value = lookupValue(data, field.getLabel());
        }
        String strValue = value != null ? value.toString() : "";

        boolean anyReplaced = false;

        // 1. Body paragraphs (stop after first replacement to prevent repeating across document)
        for (XWPFParagraph p : doc.getParagraphs()) {
            if (replaceTokenInParagraph(p, token1, token2, token3, tokenLabel, strValue, field, value, fileStorageService)) {
                return true;
            }
        }

        // 2. Tables
        for (XWPFTable t : doc.getTables()) {
            for (XWPFTableRow r : t.getRows()) {
                for (XWPFTableCell c : r.getTableCells()) {
                    for (XWPFParagraph p : c.getParagraphs()) {
                        if (replaceTokenInParagraph(p, token1, token2, token3, tokenLabel, strValue, field, value, fileStorageService)) {
                            return true;
                        }
                    }
                }
            }
        }

        // 3. Headers and Footers
        for (XWPFHeader h : doc.getHeaderList()) {
            for (XWPFParagraph p : h.getParagraphs()) {
                if (replaceTokenInParagraph(p, token1, token2, token3, tokenLabel, strValue, field, value, fileStorageService)) {
                    anyReplaced = true;
                }
            }
        }
        for (XWPFFooter f : doc.getFooterList()) {
            for (XWPFParagraph p : f.getParagraphs()) {
                if (replaceTokenInParagraph(p, token1, token2, token3, tokenLabel, strValue, field, value, fileStorageService)) {
                    anyReplaced = true;
                }
            }
        }

        return anyReplaced;
    }

    private static boolean replaceTokenInParagraph(XWPFParagraph p, String token1, String token2, String token3, String tokenLabel,
                                                   String strValue, TemplateField field, Object rawValue, FileStorageService fileStorageService) {
        String pText = p.getText();
        if (pText == null || pText.isEmpty()) return false;

        String foundToken = null;
        if (pText.contains(token1)) foundToken = token1;
        else if (pText.contains(token2)) foundToken = token2;
        else if (pText.contains(token3)) foundToken = token3;
        else if (tokenLabel != null && pText.contains(tokenLabel)) foundToken = tokenLabel;

        if (foundToken == null) return false;

        // Check single run
        for (int ri = 0; ri < p.getRuns().size(); ri++) {
            XWPFRun r = p.getRuns().get(ri);
            String rText = r.text();
            if (rText == null) rText = r.toString();
            if (rText != null && rText.contains(foundToken)) {
                if (field.getDataType() == TemplateFieldDataType.IMAGE || isImageLikeValue(rawValue)) {
                    byte[] imgBytes = extractImageBytes(rawValue, fileStorageService);
                    if ((imgBytes == null || imgBytes.length == 0) && field.getTableColumns() != null) {
                        try {
                            tools.jackson.databind.JsonNode n = new tools.jackson.databind.ObjectMapper().readTree(field.getTableColumns());
                            if (n.has("imageKey")) {
                                imgBytes = extractImageBytes(n.get("imageKey").asText(), fileStorageService);
                            }
                            if ((imgBytes == null || imgBytes.length == 0) && n.has("imageUrl")) {
                                imgBytes = extractImageBytes(n.get("imageUrl").asText(), fileStorageService);
                            }
                        } catch (Exception ignored) {}
                    }
                    if (imgBytes != null && imgBytes.length > 0) {
                        try {
                            imgBytes = ensureSupportedPictureBytes(imgBytes);
                            int[] dims = parseImageDimensions(field);
                            int picType = detectPictureType(imgBytes);
                            r.setText(rText.replace(foundToken, ""), 0);
                            clearRunHighlight(r);
                            r.addPicture(
                                    new java.io.ByteArrayInputStream(imgBytes),
                                    picType,
                                    "sig." + getPictureExtension(picType),
                                    org.apache.poi.util.Units.pixelToEMU(dims[0]),
                                    org.apache.poi.util.Units.pixelToEMU(dims[1])
                            );
                            return true;
                        } catch (Exception e) {
                            log.error("Failed to insert signature image for field {}", field.getFieldKey(), e);
                        }
                    }
                    // For IMAGE or image-like fields: never write raw string/base64 as text! Clean placeholder and return true.
                    r.setText(rText.replace(foundToken, ""), 0);
                    clearRunHighlight(r);
                    return true;
                }
                if (isImageLikeValue(strValue)) {
                    r.setText(rText.replace(foundToken, ""), 0);
                    return true;
                }
                String valToInsert = strValue;
                int tokenIdx = rText.indexOf(foundToken);
                boolean precededByColonWithoutSpace = (tokenIdx > 0 && rText.charAt(tokenIdx - 1) == ':');
                if (!precededByColonWithoutSpace && tokenIdx == 0 && ri > 0) {
                    XWPFRun prevRun = p.getRuns().get(ri - 1);
                    String prevText = prevRun.text();
                    if (prevText == null) prevText = prevRun.toString();
                    if (prevText != null && prevText.endsWith(":")) {
                        precededByColonWithoutSpace = true;
                    }
                }
                if (precededByColonWithoutSpace && !valToInsert.startsWith(" ") && !valToInsert.isEmpty()) {
                    valToInsert = " " + valToInsert;
                }
                r.setText(rText.replace(foundToken, valToInsert), 0);
                return true;
            }
        }

        // If split across runs, merge and replace
        mergeRuns(p);
        if (!p.getRuns().isEmpty()) {
            XWPFRun r = p.getRuns().get(0);
            String rText = r.getText(0);
            if (rText != null && rText.contains(foundToken)) {
                if (field.getDataType() == TemplateFieldDataType.IMAGE || isImageLikeValue(rawValue)) {
                    byte[] imgBytes = extractImageBytes(rawValue, fileStorageService);
                    if ((imgBytes == null || imgBytes.length == 0) && field.getTableColumns() != null) {
                        try {
                            tools.jackson.databind.JsonNode n = new tools.jackson.databind.ObjectMapper().readTree(field.getTableColumns());
                            if (n.has("imageKey")) {
                                imgBytes = extractImageBytes(n.get("imageKey").asText(), fileStorageService);
                            }
                            if ((imgBytes == null || imgBytes.length == 0) && n.has("imageUrl")) {
                                imgBytes = extractImageBytes(n.get("imageUrl").asText(), fileStorageService);
                            }
                        } catch (Exception ignored) {}
                    }
                    if (imgBytes != null && imgBytes.length > 0) {
                        try {
                            imgBytes = ensureSupportedPictureBytes(imgBytes);
                            int[] dims = parseImageDimensions(field);
                            int picType = detectPictureType(imgBytes);
                            r.setText(rText.replace(foundToken, ""), 0);
                            clearRunHighlight(r);
                            r.addPicture(
                                    new java.io.ByteArrayInputStream(imgBytes),
                                    picType,
                                    "sig." + getPictureExtension(picType),
                                    org.apache.poi.util.Units.pixelToEMU(dims[0]),
                                    org.apache.poi.util.Units.pixelToEMU(dims[1])
                            );
                            return true;
                        } catch (Exception e) {
                            log.error("Failed to insert signature image for field {}", field.getFieldKey(), e);
                        }
                    }
                    // For IMAGE or image-like fields: never write raw string/base64 as text! Clean placeholder and return true.
                    r.setText(rText.replace(foundToken, ""), 0);
                    clearRunHighlight(r);
                    return true;
                }
                if (isImageLikeValue(strValue)) {
                    r.setText(rText.replace(foundToken, ""), 0);
                    return true;
                }
                String valToInsert = strValue;
                int tokenIdx = rText.indexOf(foundToken);
                if (tokenIdx > 0 && rText.charAt(tokenIdx - 1) == ':' && !valToInsert.startsWith(" ") && !valToInsert.isEmpty()) {
                    valToInsert = " " + valToInsert;
                }
                r.setText(rText.replace(foundToken, valToInsert), 0);
                return true;
            }
        }
        return false;
    }

    private static void setupAnchorProperties(
            CTDrawing drawing,
            CTInline inline,
            String wrapMode,
            double xPt,
            double yPt,
            boolean relativeToParagraph,
            double paraOffsetYPt,
            boolean isInCell
    ) {
        CTAnchor anchor = CTAnchor.Factory.newInstance();
        anchor.setSimplePos2(false);
        anchor.addNewSimplePos().setX(0);
        anchor.getSimplePos().setY(0);

        anchor.addNewPositionH().setRelativeFrom(STRelFromH.PAGE);
        anchor.getPositionH().setPosOffset((int) Math.round(Math.max(0.0, xPt) * 12700));

        if (relativeToParagraph) {
            anchor.addNewPositionV().setRelativeFrom(STRelFromV.PARAGRAPH);
            anchor.getPositionV().setPosOffset((int) Math.round(paraOffsetYPt * 12700));
        } else {
            anchor.addNewPositionV().setRelativeFrom(STRelFromV.PAGE);
            anchor.getPositionV().setPosOffset((int) Math.round(Math.max(0.0, yPt) * 12700));
        }

        anchor.setExtent(inline.getExtent());
        var effectExtent = anchor.addNewEffectExtent();
        effectExtent.setB(0);
        effectExtent.setL(0);
        effectExtent.setR(0);
        effectExtent.setT(0);

        String wm = wrapMode != null ? wrapMode.toLowerCase() : "front";
        switch (wm) {
            case "behind":
                anchor.addNewWrapNone();
                anchor.setBehindDoc(true);
                break;
            case "square":
                var ws = anchor.addNewWrapSquare();
                ws.setDistT(0); ws.setDistB(0); ws.setDistL(0); ws.setDistR(0);
                anchor.setBehindDoc(false);
                break;
            case "top-bottom":
                var wtb = anchor.addNewWrapTopAndBottom();
                wtb.setDistT(0); wtb.setDistB(0);
                anchor.setBehindDoc(false);
                break;
            case "tight":
            case "through":
            case "front":
            default:
                anchor.addNewWrapNone();
                anchor.setBehindDoc(false);
                break;
        }

        var docPr = anchor.addNewDocPr();
        long id = inline.getDocPr() != null && inline.getDocPr().getId() > 0 ? inline.getDocPr().getId() : 101L;
        docPr.setId(id);
        docPr.setName(inline.getDocPr() != null && inline.getDocPr().getName() != null ? inline.getDocPr().getName() : "Drawing " + id);
        docPr.setDescr("signature.png");

        var cNvGfPr = anchor.addNewCNvGraphicFramePr();
        cNvGfPr.addNewGraphicFrameLocks().setNoChangeAspect(true);

        anchor.setGraphic(inline.getGraphic());
        anchor.setRelativeHeight(251658240L);
        anchor.setLocked(false);
        anchor.setLayoutInCell(isInCell);
        anchor.setAllowOverlap(true);
        anchor.setDistT(0);
        anchor.setDistB(0);
        anchor.setDistL(0);
        anchor.setDistR(0);

        drawing.removeInline(0);
        drawing.addNewAnchor().set(anchor);
    }

    private static void applyImageFieldToDoc(XWPFDocument doc, TemplateField field, Map<String, Object> data, FileStorageService fileStorageService) {
        Object value = lookupValue(data, field.getFieldKey());
        byte[] imageBytes = extractImageBytes(value, fileStorageService);

        // Fallback: If value was not provided in data, check if field's tableColumns has imageUrl or imageKey
        if ((imageBytes == null || imageBytes.length == 0) && field.getTableColumns() != null) {
            try {
                tools.jackson.databind.JsonNode n = new tools.jackson.databind.ObjectMapper().readTree(field.getTableColumns());
                if (n.has("imageKey")) {
                    imageBytes = extractImageBytes(n.get("imageKey").asText(), fileStorageService);
                }
                if ((imageBytes == null || imageBytes.length == 0) && n.has("imageUrl")) {
                    imageBytes = extractImageBytes(n.get("imageUrl").asText(), fileStorageService);
                }
            } catch (Exception ignored) {}
        }

        // Extract wrapping & coordinate config from tableColumns
        String wrapMode = "inline";
        Double xPt = null;
        Double yPt = null;
        Double paraOffsetYPt = null;
        Integer explicitBodyAnchor = null;
        // Historical absolute coordinates are page-relative unless explicitly anchored to a paragraph.
        boolean relativeToParagraph = false;
        if (field.getTableColumns() != null && !field.getTableColumns().isBlank()) {
            try {
                tools.jackson.databind.JsonNode n = new tools.jackson.databind.ObjectMapper().readTree(field.getTableColumns());
                if (n.has("wrapMode")) wrapMode = n.get("wrapMode").asText("inline");
                if (n.has("anchorParagraphIndex") && !n.has("anchorTableIndex") && field.getTableIndex() == null) {
                    int configured = n.path("anchorParagraphIndex").asInt(-1);
                    if (configured >= 0 && configured < doc.getParagraphs().size()) explicitBodyAnchor = configured;
                }
                if (n.has("xPt")) xPt = n.get("xPt").asDouble();
                else if (n.has("left")) xPt = n.get("left").asDouble() * 72.0 / 96.0;
                if (n.has("yPt")) yPt = n.get("yPt").asDouble();
                else if (n.has("top")) yPt = (n.get("top").asDouble() % 1155) * 72.0 / 96.0;
                if (n.has("paraOffsetYPt")) paraOffsetYPt = n.get("paraOffsetYPt").asDouble();
                else if (n.has("paraOffsetY")) paraOffsetYPt = n.get("paraOffsetY").asDouble() * 72.0 / 96.0;
                relativeToParagraph = paraOffsetYPt != null || "paragraph".equalsIgnoreCase(n.path("relativeTo").asText());
                if (n.has("relativeTo") && "page".equalsIgnoreCase(n.get("relativeTo").asText()) && !n.has("paraOffsetYPt") && !n.has("paraOffsetY")) {
                    relativeToParagraph = false;
                }
            } catch (Exception ignored) {}
        }

        // STEP 1: Check if field is inside a table cell (or anchored to a table cell)
        XWPFTableCell targetCell = null;
        int tableIdx = field.getTableIndex() != null ? field.getTableIndex() : -1;
        int rowIdx = field.getTableRowIndex() != null ? field.getTableRowIndex() : -1;
        int cellIdx = -1;

        if (field.getTableColumns() != null && !field.getTableColumns().isBlank()) {
            try {
                tools.jackson.databind.JsonNode n = new tools.jackson.databind.ObjectMapper().readTree(field.getTableColumns());
                if (tableIdx < 0 && n.has("anchorTableIndex")) {
                    tableIdx = n.path("anchorTableIndex").asInt(-1);
                }
                if (rowIdx < 0 && n.has("anchorRowIndex")) {
                    rowIdx = n.path("anchorRowIndex").asInt(0);
                }
                if (n.has("anchorCellIndex")) {
                    cellIdx = n.path("anchorCellIndex").asInt(-1);
                } else if (n.has("cellIndex")) {
                    cellIdx = n.path("cellIndex").asInt(-1);
                }
            } catch (Exception ignored) {}
        }

        // 1a. Direct coordinate lookup in doc.getTables()
        if (tableIdx >= 0 && tableIdx < doc.getTables().size()) {
            XWPFTable tbl = doc.getTables().get(tableIdx);
            int rIdx = Math.max(0, rowIdx);
            if (rIdx < tbl.getRows().size()) {
                XWPFTableRow row = tbl.getRow(rIdx);
                if (cellIdx >= 0 && cellIdx < row.getTableCells().size()) {
                    targetCell = row.getCell(cellIdx);
                } else {
                    for (XWPFTableCell c : row.getTableCells()) {
                        String cText = c.getText();
                        if (cText != null && (cText.contains("[" + field.getFieldKey() + "]") || cText.contains(field.getFieldKey()))) {
                            targetCell = c;
                            break;
                        }
                    }
                    if (targetCell == null && !row.getTableCells().isEmpty()) {
                        targetCell = row.getCell(0);
                    }
                }
            }
        }

        // 1b. Search all tables for token "[" + field.getFieldKey() + "]"
        String token = "[" + field.getFieldKey() + "]";
        if (targetCell == null && explicitBodyAnchor == null) {
            for (XWPFTable tbl : doc.getTables()) {
                for (XWPFTableRow row : tbl.getRows()) {
                    for (XWPFTableCell cell : row.getTableCells()) {
                        String cText = cell.getText();
                        if (cText != null && cText.contains(token)) {
                            targetCell = cell;
                            break;
                        }
                    }
                    if (targetCell != null) break;
                }
                if (targetCell != null) break;
            }
        }

        // 1c. Search all tables for matching fieldKey / fieldLabel (signature block heuristic)
        if (targetCell == null && explicitBodyAnchor == null) {
            for (int ti = doc.getTables().size() - 1; ti >= 0; ti--) {
                XWPFTable tbl = doc.getTables().get(ti);
                for (XWPFTableRow row : tbl.getRows()) {
                    for (XWPFTableCell cell : row.getTableCells()) {
                        String cText = cell.getText();
                        if (cText != null) {
                            String normText = cText.toLowerCase();
                            String normKey = field.getFieldKey().toLowerCase().replace("_", " ");
                            String normLabel = field.getLabel() != null ? field.getLabel().toLowerCase().trim() : "";
                            if ((!normLabel.isEmpty() && normText.contains(normLabel)) ||
                                normText.contains(normKey) ||
                                (normKey.contains("truong don vi") && normText.contains("trưởng đơn vị")) ||
                                (normKey.contains("nguoi bao cao") && normText.contains("người báo cáo"))) {
                                targetCell = cell;
                                break;
                            }
                        }
                    }
                    if (targetCell != null) break;
                }
                if (targetCell != null) break;
            }
        }

        // STEP 2: If targetCell was found, handle IN-CELL insertion
        if (targetCell != null) {
            // Strip any lingering <br> from targetCell to avoid signature pushdown
            for (XWPFParagraph p : targetCell.getParagraphs()) {
                for (XWPFRun r : p.getRuns()) {
                    var ctr = r.getCTR();
                    if (ctr != null && ctr.sizeOfBrArray() > 0) {
                        for (int b = ctr.sizeOfBrArray() - 1; b >= 0; b--) {
                            ctr.removeBr(b);
                        }
                    }
                }
            }

            // First look for token in any paragraph of the cell
            XWPFParagraph targetPara = null;
            for (XWPFParagraph p : targetCell.getParagraphs()) {
                if (p.getText() != null && p.getText().contains(token)) {
                    targetPara = p;
                    break;
                }
            }

            if (imageBytes != null && imageBytes.length > 0) {
                try {
                    imageBytes = ensureSupportedPictureBytes(imageBytes);
                    int[] dims = parseImageDimensions(field);
                    int picType = detectPictureType(imageBytes);

                    // Auto-clamp image width to fit cell content width
                    double cellWidthPt = 180.0;
                    try {
                        if (targetCell.getCTTc() != null && targetCell.getCTTc().getTcPr() != null && targetCell.getCTTc().getTcPr().getTcW() != null) {
                            Object wObj = targetCell.getCTTc().getTcPr().getTcW().getW();
                            if (wObj != null) {
                                double dxa = Double.parseDouble(wObj.toString());
                                if (dxa > 0) cellWidthPt = dxa / 20.0;
                            }
                        }
                    } catch (Exception ignored) {}
                    double maxContentWidthPx = Math.max(60.0, (cellWidthPt - 10.8) * (96.0 / 72.0));
                    if (dims[0] > maxContentWidthPx) {
                        double ratio = (double) dims[1] / dims[0];
                        dims[0] = (int) Math.round(maxContentWidthPx);
                        dims[1] = (int) Math.round(maxContentWidthPx * ratio);
                    }

                    if (targetPara != null) {
                        // Replace the token inside targetPara with picture
                        for (XWPFRun r : targetPara.getRuns()) {
                            String rText = r.text();
                            if (rText == null) rText = r.toString();
                            if (rText != null && rText.contains(token)) {
                                r.setText(rText.replace(token, ""), 0);
                                clearRunHighlight(r);
                                r.addPicture(
                                        new java.io.ByteArrayInputStream(imageBytes),
                                        picType,
                                        "signature." + getPictureExtension(picType),
                                        org.apache.poi.util.Units.pixelToEMU(dims[0]),
                                        org.apache.poi.util.Units.pixelToEMU(dims[1])
                                );
                                var drawings = r.getCTR().getDrawingList();
                                if (!drawings.isEmpty() && !"inline".equalsIgnoreCase(wrapMode)) {
                                    var drawing = drawings.get(drawings.size() - 1);
                                    if (drawing.sizeOfInlineArray() == 1) {
                                        setupAnchorProperties(
                                                drawing,
                                                drawing.getInlineArray(0),
                                                wrapMode,
                                                xPt != null ? xPt : 90.0,
                                                yPt != null ? yPt : 100.0,
                                                relativeToParagraph,
                                                paraOffsetYPt != null ? paraOffsetYPt : 18.0,
                                                true // isInCell
                                        );
                                    }
                                } else {
                                    targetPara.setAlignment(ParagraphAlignment.CENTER);
                                }
                                return;
                            }
                        }
                    } else {
                        // NO token found in cell (cell contains title like "TÁC GIẢ\n(Ký ghi rõ họ tên)")
                        // Find signer paragraph (e.g. "(Ký ghi rõ họ tên)") in cell to insert signature BEFORE it
                        List<XWPFParagraph> cellParagraphs = targetCell.getParagraphs();
                        XWPFParagraph signerPara = null;
                        int signerParaIdx = -1;
                        for (int pi = 0; pi < cellParagraphs.size(); pi++) {
                            XWPFParagraph cp = cellParagraphs.get(pi);
                            String cpText = cp.getText() != null ? cp.getText().toLowerCase() : "";
                            String cpNorm = java.text.Normalizer.normalize(cpText, java.text.Normalizer.Form.NFD)
                                    .replaceAll("\\p{InCombiningDiacriticalMarks}+", "").replace("đ", "d").trim();
                            if (cpNorm.contains("ghi ro ho ten") || cpNorm.contains("ky va ghi ro") || cpNorm.contains("ky, ghi ro")
                                    || cpNorm.contains("ky ten") || cpNorm.contains("dong dau")
                                    || (cpNorm.startsWith("(") && cpNorm.contains("ky")) || cpNorm.equals("(") || cpNorm.equals("ky")) {
                                signerPara = cp;
                                signerParaIdx = pi;
                                break;
                            }
                        }

                        XWPFParagraph sigPara = null;
                        if (signerPara != null && signerParaIdx > 0) {
                            XWPFParagraph prevPara = cellParagraphs.get(signerParaIdx - 1);
                            if (prevPara.getText() == null || prevPara.getText().trim().isEmpty()) {
                                sigPara = prevPara;
                                while (!sigPara.getRuns().isEmpty()) sigPara.removeRun(0);
                            } else {
                                try {
                                    org.apache.xmlbeans.XmlCursor cursor = signerPara.getCTP().newCursor();
                                    sigPara = targetCell.insertNewParagraph(cursor);
                                    cursor.dispose();
                                } catch (Exception e) {
                                    sigPara = targetCell.addParagraph();
                                }
                            }
                        } else if (signerPara != null) {
                            try {
                                org.apache.xmlbeans.XmlCursor cursor = signerPara.getCTP().newCursor();
                                sigPara = targetCell.insertNewParagraph(cursor);
                                cursor.dispose();
                            } catch (Exception e) {
                                sigPara = targetCell.addParagraph();
                            }
                        } else {
                            sigPara = targetCell.addParagraph();
                        }

                        sigPara.setAlignment(ParagraphAlignment.CENTER);
                        sigPara.setSpacingBefore(60);
                        sigPara.setSpacingAfter(60);
                        XWPFRun sigRun = sigPara.createRun();
                        clearRunHighlight(sigRun);
                        sigRun.addPicture(
                                new java.io.ByteArrayInputStream(imageBytes),
                                picType,
                                "signature." + getPictureExtension(picType),
                                org.apache.poi.util.Units.pixelToEMU(dims[0]),
                                org.apache.poi.util.Units.pixelToEMU(dims[1])
                        );

                        var drawings = sigRun.getCTR().getDrawingList();
                        if (!drawings.isEmpty() && !"inline".equalsIgnoreCase(wrapMode)) {
                            var drawing = drawings.get(drawings.size() - 1);
                            if (drawing.sizeOfInlineArray() == 1) {
                                setupAnchorProperties(
                                        drawing,
                                        drawing.getInlineArray(0),
                                        wrapMode,
                                        xPt != null ? xPt : 90.0,
                                        yPt != null ? yPt : 100.0,
                                        relativeToParagraph,
                                        paraOffsetYPt != null ? paraOffsetYPt : 18.0,
                                        true // isInCell
                                );
                            }
                        }

                        // Ensure trailing empty paragraphs below signerPara are removed so (Ký ghi rõ họ tên) stays at bottom
                        if (signerPara != null) {
                            List<XWPFParagraph> updatedParagraphs = targetCell.getParagraphs();
                            int sIdx = updatedParagraphs.indexOf(signerPara);
                            if (sIdx >= 0) {
                                for (int i = updatedParagraphs.size() - 1; i > sIdx; i--) {
                                    XWPFParagraph extra = updatedParagraphs.get(i);
                                    if (extra.getText() == null || extra.getText().trim().isEmpty()) {
                                        targetCell.removeParagraph(i);
                                    }
                                }
                            }
                        }
                        return;
                    }
                } catch (Exception e) {
                    log.error("Failed to insert signature image into table cell for field {}", field.getFieldKey(), e);
                }
            } else {
                // If no image bytes available: clean the [token] if present
                if (targetPara != null) {
                    for (XWPFRun r : targetPara.getRuns()) {
                        String rText = r.text();
                        if (rText != null && rText.contains(token)) {
                            r.setText(rText.replace(token, ""), 0);
                            clearRunHighlight(r);
                        }
                    }
                }
            }
            return;
        }

        // STEP 3: Fallback for body paragraphs (outside table)
        XWPFParagraph bodyPara = explicitBodyAnchor != null ? doc.getParagraphs().get(explicitBodyAnchor) : DocxTextIndexer.findParagraph(doc, field);
        if (bodyPara == null) {
            List<XWPFParagraph> paragraphs = doc.getParagraphs();
            if (paragraphs.isEmpty()) return;
            int pIdx = Math.min(Math.max(0, field.getParagraphIndex()), paragraphs.size() - 1);
            bodyPara = paragraphs.get(pIdx);
        }

        if (imageBytes != null && imageBytes.length > 0) {
            try {
                imageBytes = ensureSupportedPictureBytes(imageBytes);
                int[] dims = parseImageDimensions(field);
                int picType = detectPictureType(imageBytes);

                String tokenImg = "[" + field.getFieldKey() + "]";
                boolean tokenReplaced = false;
                XWPFRun picRun = null;
                for (XWPFRun r : bodyPara.getRuns()) {
                    String rText = DocxTextIndexer.getRunFullText(r);
                    if (rText != null && rText.contains(tokenImg)) {
                        r.setText(rText.replace(tokenImg, ""), 0);
                        clearRunHighlight(r);
                        picRun = r;
                        r.addPicture(
                                new java.io.ByteArrayInputStream(imageBytes),
                                picType,
                                "signature." + getPictureExtension(picType),
                                org.apache.poi.util.Units.pixelToEMU(dims[0]),
                                org.apache.poi.util.Units.pixelToEMU(dims[1])
                        );
                        tokenReplaced = true;
                        break;
                    }
                }
                if (!tokenReplaced) {
                    picRun = bodyPara.createRun();
                    clearRunHighlight(picRun);
                    picRun.addPicture(
                            new java.io.ByteArrayInputStream(imageBytes),
                            picType,
                            "signature." + getPictureExtension(picType),
                            org.apache.poi.util.Units.pixelToEMU(dims[0]),
                            org.apache.poi.util.Units.pixelToEMU(dims[1])
                    );
                }

                // If floating in body (strictly outside table):
                if (!"inline".equalsIgnoreCase(wrapMode) && picRun != null && !(bodyPara.getBody() instanceof XWPFTableCell)) {
                    var drawings = picRun.getCTR().getDrawingList();
                    if (!drawings.isEmpty()) {
                        var drawing = drawings.get(drawings.size() - 1);
                        if (drawing.sizeOfInlineArray() == 1) {
                            setupAnchorProperties(
                                    drawing,
                                    drawing.getInlineArray(0),
                                    wrapMode,
                                    xPt != null ? xPt : 380.0,
                                    yPt != null ? yPt : 100.0,
                                    relativeToParagraph,
                                    paraOffsetYPt != null ? paraOffsetYPt : 15.0,
                                    false // isInCell
                            );
                            return;
                        }
                    }
                }

                // Collapse empty placeholder paragraphs immediately following bodyPara before "(Ký và ghi rõ họ tên)"
                int bodyParaIdx = doc.getParagraphs().indexOf(bodyPara);
                if (bodyParaIdx >= 0) {
                    int checkIdx = bodyParaIdx + 1;
                    int removedCount = 0;
                    while (checkIdx < doc.getParagraphs().size() && removedCount < 4) {
                        XWPFParagraph nextP = doc.getParagraphs().get(checkIdx);
                        String nextTxt = nextP.getText();
                        if (nextTxt == null || nextTxt.trim().isEmpty()) {
                            int posInBody = doc.getBodyElements().indexOf(nextP);
                            if (posInBody >= 0) {
                                doc.removeBodyElement(posInBody);
                                removedCount++;
                                continue;
                            }
                        }
                        break;
                    }
                }
            } catch (Exception e) {
                log.error("Failed to insert signature image into body paragraph for field {}", field.getFieldKey(), e);
            }
        }
    }

    private static void applyTextFieldToDoc(XWPFDocument doc, TemplateField field, Map<String, Object> data, FileStorageService fileStorageService) {
        if (field.getDataType() == TemplateFieldDataType.IMAGE) {
            applyImageFieldToDoc(doc, field, data, fileStorageService);
            return;
        }

        Object value = lookupValue(data, field.getFieldKey());
        String strValue = value != null ? value.toString() : "";

        XWPFParagraph paragraph = null;
        if (field.getTableIndex() != null && field.getTableIndex() >= 0 && field.getTableIndex() < doc.getTables().size()) {
            XWPFTable tbl = doc.getTables().get(field.getTableIndex());
            int rowIdx = field.getTableRowIndex() != null ? field.getTableRowIndex() : 0;
            if (rowIdx >= 0 && rowIdx < tbl.getRows().size()) {
                XWPFTableRow row = tbl.getRow(rowIdx);
                int targetCellIdx = 0;
                if (field.getTableColumns() != null) {
                    try {
                        tools.jackson.databind.JsonNode n = new tools.jackson.databind.ObjectMapper().readTree(field.getTableColumns());
                        if (n.has("cellIndex")) {
                            targetCellIdx = n.get("cellIndex").asInt();
                        }
                    } catch (Exception ignored) {}
                }
                // Run index inside paragraph must NOT hijack cell index in row (Finding C4)
                for (int ci = 0; ci < row.getTableCells().size(); ci++) {
                    XWPFTableCell c = row.getTableCells().get(ci);
                    String cText = c.getText();
                    if (cText != null && (cText.contains("[" + field.getFieldKey() + "]") || cText.contains(field.getFieldKey()))) {
                        targetCellIdx = ci;
                        break;
                    }
                }
                if (targetCellIdx >= 0 && targetCellIdx < row.getTableCells().size()) {
                    XWPFTableCell cell = row.getCell(targetCellIdx);
                    if (cell != null && !cell.getParagraphs().isEmpty()) {
                        int pIdx = Math.min(Math.max(0, field.getParagraphIndex()), cell.getParagraphs().size() - 1);
                        paragraph = cell.getParagraphs().get(pIdx);
                    }
                }
            }
        }
        if (paragraph == null && field.getDataType() == TemplateFieldDataType.IMAGE) {
            // Check if any table cell across the entire document matches the fieldKey or fieldLabel
            for (int ti = doc.getTables().size() - 1; ti >= 0; ti--) {
                XWPFTable tbl = doc.getTables().get(ti);
                for (XWPFTableRow row : tbl.getRows()) {
                    for (XWPFTableCell cell : row.getTableCells()) {
                        String cText = cell.getText();
                        if (cText != null) {
                            String normText = cText.toLowerCase();
                            String normKey = field.getFieldKey().toLowerCase().replace("_", " ");
                            String normLabel = field.getLabel() != null ? field.getLabel().toLowerCase().trim() : "";
                            if ((!normLabel.isEmpty() && normText.contains(normLabel)) ||
                                normText.contains(normKey) ||
                                (normKey.contains("truong don vi") && normText.contains("trưởng đơn vị")) ||
                                (normKey.contains("nguoi bao cao") && normText.contains("người báo cáo"))) {
                                if (!cell.getParagraphs().isEmpty()) {
                                    paragraph = cell.getParagraphs().get(cell.getParagraphs().size() - 1);
                                    break;
                                }
                            }
                        }
                    }
                    if (paragraph != null) break;
                }
                if (paragraph != null) break;
            }
        }
        if (paragraph == null) {
            List<XWPFParagraph> paragraphs = doc.getParagraphs();
            if (paragraphs.isEmpty()) return;
            if (field.getDataType() == TemplateFieldDataType.IMAGE && field.getParagraphIndex() <= 0) {
                paragraph = paragraphs.get(paragraphs.size() - 1);
            } else {
                int pIdx = Math.min(Math.max(0, field.getParagraphIndex()), paragraphs.size() - 1);
                paragraph = paragraphs.get(pIdx);
            }
        }

        List<XWPFRun> runs = paragraph.getRuns();
        if (runs.isEmpty()) {
            if (field.getDataType() == TemplateFieldDataType.IMAGE || isImageLikeValue(value)) {
                byte[] imageBytes = extractImageBytes(value, fileStorageService);
                if (imageBytes != null && imageBytes.length > 0) {
                    try {
                        imageBytes = ensureSupportedPictureBytes(imageBytes);
                        int[] dims = parseImageDimensions(field);
                        int picType = detectPictureType(imageBytes);
                        XWPFRun imgRun = paragraph.createRun();
                        applyRunFontFormatting(imgRun, null, paragraph);
                        clearRunHighlight(imgRun);
                        imgRun.addPicture(
                                new java.io.ByteArrayInputStream(imageBytes),
                                picType,
                                "signature." + getPictureExtension(picType),
                                org.apache.poi.util.Units.pixelToEMU(dims[0]),
                                org.apache.poi.util.Units.pixelToEMU(dims[1])
                        );
                    } catch (Exception e) {
                        log.error("Failed to embed digital signature image for field {}", field.getFieldKey(), e);
                    }
                }
                return;
            }
            if (isImageLikeValue(strValue)) {
                return;
            }
            XWPFRun newRun = paragraph.createRun();
            newRun.setText(strValue);
            applyRunFontFormatting(newRun, null, paragraph);
            return;
        }

        int targetOffset = Math.max(0, field.getStartOffset());
        int acc = 0;
        int targetRunIndex = -1;
        int offsetInRun = 0;

        for (int i = 0; i < runs.size(); i++) {
            XWPFRun r = runs.get(i);
            String txt = r.text();
            if (txt == null || txt.isEmpty()) txt = r.toString();
            if (txt == null) txt = "";
            int len = txt.length();

            if (targetOffset < acc + len || (i == runs.size() - 1 && targetOffset >= acc + len)) {
                targetRunIndex = i;
                offsetInRun = Math.min(Math.max(0, targetOffset - acc), len);
                break;
            }
            acc += len;
        }

        if (targetRunIndex < 0) {
            targetRunIndex = Math.min(Math.max(0, field.getRunIndex()), runs.size() - 1);
            offsetInRun = targetOffset;
        }

        XWPFRun originalRun = runs.get(targetRunIndex);
        String fullText = originalRun.text();
        if (fullText == null || fullText.isEmpty()) fullText = originalRun.toString();
        if (fullText == null) fullText = "";

        // Capture style from originalRun BEFORE removing it from paragraph (prevents XmlValueDisconnectedException)
        RunStyle style = RunStyle.from(originalRun, paragraph);

        int insertAt = paragraph.getRuns().indexOf(originalRun);
        if (insertAt < 0) insertAt = 0;
        paragraph.removeRun(insertAt);

        int safeStart = offsetInRun;
        int safeEnd = safeStart;

        String remainder = fullText.substring(safeStart);
        String bracketToken = "[" + field.getFieldKey() + "]";
        int bIdx = fullText.indexOf(bracketToken);
        if (bIdx >= 0) {
            safeStart = bIdx;
            safeEnd = bIdx + bracketToken.length();
        } else if (isDotLinePattern(fullText)) {
            safeStart = 0;
            safeEnd = fullText.length();
        } else if (isDotLinePattern(remainder)) {
            safeEnd = fullText.length();
        } else {
            int dotStart = findDotLineStart(fullText);
            if (dotStart >= 0 && safeStart >= dotStart) {
                safeStart = dotStart;
                safeEnd = fullText.length();
            } else if (field.getEndOffset() > field.getStartOffset()) {
                int endInRun = Math.min(Math.max(safeStart, field.getEndOffset() - acc), fullText.length());
                safeEnd = endInRun;
            }
        }

        if (safeStart > 0) {
            XWPFRun before = paragraph.insertNewRun(insertAt++);
            before.setText(fullText.substring(0, safeStart));
            style.applyTo(before);
        }

        if (field.getDataType() == TemplateFieldDataType.IMAGE || isImageLikeValue(value)) {
            byte[] imageBytes = extractImageBytes(value, fileStorageService);
            if ((imageBytes == null || imageBytes.length == 0) && field.getTableColumns() != null) {
                try {
                    tools.jackson.databind.JsonNode n = new tools.jackson.databind.ObjectMapper().readTree(field.getTableColumns());
                    if (n.has("imageKey")) {
                        imageBytes = extractImageBytes(n.get("imageKey").asText(), fileStorageService);
                    }
                    if ((imageBytes == null || imageBytes.length == 0) && n.has("imageUrl")) {
                        imageBytes = extractImageBytes(n.get("imageUrl").asText(), fileStorageService);
                    }
                } catch (Exception ignored) {}
            }
            if (imageBytes != null && imageBytes.length > 0) {
                try {
                    imageBytes = ensureSupportedPictureBytes(imageBytes);
                    int[] dims = parseImageDimensions(field);
                    int picType = detectPictureType(imageBytes);
                    XWPFRun imgRun = paragraph.insertNewRun(insertAt++);
                    style.applyTo(imgRun);
                    clearRunHighlight(imgRun);
                    imgRun.addPicture(
                            new java.io.ByteArrayInputStream(imageBytes),
                            picType,
                            "signature." + getPictureExtension(picType),
                            org.apache.poi.util.Units.pixelToEMU(dims[0]),
                            org.apache.poi.util.Units.pixelToEMU(dims[1])
                    );
                } catch (Exception e) {
                    log.error("Failed to embed digital signature image for field {}", field.getFieldKey(), e);
                }
            }
            if (safeEnd < fullText.length()) {
                XWPFRun after = paragraph.insertNewRun(insertAt++);
                after.setText(fullText.substring(safeEnd));
                style.applyTo(after);
            }
            return;
        } else {
            if (isImageLikeValue(strValue)) {
                return;
            }
            XWPFRun valueRun = paragraph.insertNewRun(insertAt++);
            String textToInsert = strValue;
            if (safeStart > 0 && !strValue.isEmpty() && !textToInsert.startsWith(" ") && !textToInsert.startsWith("\t")) {
                String beforeText = fullText.substring(0, safeStart);
                if (!beforeText.endsWith(" ") && !beforeText.endsWith("\t")) {
                    textToInsert = " " + textToInsert;
                }
            }
            valueRun.setText(textToInsert);
            style.applyTo(valueRun);
        }

        if (safeEnd < fullText.length()) {
            XWPFRun after = paragraph.insertNewRun(insertAt++);
            after.setText(fullText.substring(safeEnd));
            style.applyTo(after);
        }

        cleanSubsequentDotRuns(paragraph, insertAt);
    }

    private static int[] parseImageDimensions(TemplateField field) {
        int width = 194;
        int height = 124;
        if (field != null && field.getTableColumns() != null && !field.getTableColumns().isBlank()) {
            try {
                tools.jackson.databind.JsonNode node = new tools.jackson.databind.ObjectMapper().readTree(field.getTableColumns());
                if (node.has("width") && node.get("width").asInt() > 0) width = node.get("width").asInt();
                if (node.has("height") && node.get("height").asInt() > 0) height = node.get("height").asInt();
            } catch (Exception ignored) {}
        }
        return new int[]{width, height};
    }

    private static List<Integer> findPageParagraphIndices(XWPFDocument doc) {
        List<Integer> result = new ArrayList<>();
        List<XWPFParagraph> ps = doc.getParagraphs();
        if (ps.isEmpty()) return result;
        result.add(0);
        for (int i = 0; i < ps.size(); i++) {
            XWPFParagraph p = ps.get(i);
            if (i > 0 && p.isPageBreak()) {
                result.add(i);
            }
            for (XWPFRun r : p.getRuns()) {
                for (org.openxmlformats.schemas.wordprocessingml.x2006.main.CTBr br : r.getCTR().getBrList()) {
                    if (br.getType() == org.openxmlformats.schemas.wordprocessingml.x2006.main.STBrType.PAGE) {
                        result.add(Math.min(i + 1, ps.size() - 1));
                    }
                }
            }
        }
        return result;
    }

    private static int detectPictureType(byte[] data) {
        if (data == null || data.length < 4) return XWPFDocument.PICTURE_TYPE_PNG;
        if ((data[0] & 0xFF) == 0xFF && (data[1] & 0xFF) == 0xD8) return XWPFDocument.PICTURE_TYPE_JPEG;
        if ((data[0] & 0xFF) == 0x47 && (data[1] & 0xFF) == 0x49 && (data[2] & 0xFF) == 0x46) return XWPFDocument.PICTURE_TYPE_GIF;
        if ((data[0] & 0xFF) == 0x42 && (data[1] & 0xFF) == 0x4D) return XWPFDocument.PICTURE_TYPE_BMP;
        return XWPFDocument.PICTURE_TYPE_PNG;
    }

    private static String getPictureExtension(int picType) {
        if (picType == XWPFDocument.PICTURE_TYPE_JPEG) return "jpg";
        if (picType == XWPFDocument.PICTURE_TYPE_GIF) return "gif";
        if (picType == XWPFDocument.PICTURE_TYPE_BMP) return "bmp";
        return "png";
    }

    public static byte[] extractImageBytes(Object value, FileStorageService fileStorageService) {
        if (value == null) return null;
        if (value instanceof byte[]) return (byte[]) value;
        if (value instanceof Map<?, ?> uploaded) {
            for (String property : List.of("fileKey", "imageKey", "url", "imageUrl", "dataUrl")) {
                Object candidate = uploaded.get(property);
                if (candidate != null) {
                    byte[] bytes = extractImageBytes(candidate, fileStorageService);
                    if (bytes != null && bytes.length > 0) return bytes;
                }
            }
            return null;
        }
        String str = value.toString().trim();
        if (str.isEmpty()) return null;
        try {
            // 1. Data URL base64 (e.g. data:image/png;base64,...)
            if (str.startsWith("data:") && str.contains(";base64,")) {
                String base64Data = str.substring(str.indexOf(";base64,") + 8);
                return java.util.Base64.getDecoder().decode(base64Data);
            }
            // 2. Pure base64 string
            if (str.length() > 100 && !str.contains("/") && !str.contains(" ") && !str.contains(".") && !str.contains(":")) {
                return java.util.Base64.getDecoder().decode(str);
            }
            // 3. HTTP or HTTPS URL (presigned MinIO URL or external URL)
            if (str.startsWith("http://") || str.startsWith("https://")) {
                String objectKey = extractObjectKeyFromUrl(str);
                if (objectKey != null && fileStorageService != null) {
                    try {
                        org.springframework.core.io.Resource res = fileStorageService.loadAsResource(objectKey);
                        if (res != null && res.exists()) {
                            return res.getInputStream().readAllBytes();
                        }
                    } catch (Exception e) {
                        log.debug("Direct load via objectKey '{}' failed: {}", objectKey, e.getMessage());
                    }
                }
                // Try raw path as well if different from objectKey
                if (fileStorageService != null) {
                    try {
                        java.net.URI uri = new java.net.URI(str);
                        String path = uri.getPath();
                        if (path != null && path.startsWith("/")) path = path.substring(1);
                        if (path != null && !path.equals(objectKey)) {
                            org.springframework.core.io.Resource res = fileStorageService.loadAsResource(path);
                            if (res != null && res.exists()) {
                                return res.getInputStream().readAllBytes();
                            }
                        }
                    } catch (Exception ignored) {}
                }
                // Fallback: download over HTTP/HTTPS
                try (java.io.InputStream in = new java.net.URI(str).toURL().openStream()) {
                    return in.readAllBytes();
                } catch (Exception e) {
                    log.warn("Could not download image from URL {}: {}", str, e.getMessage());
                }
            }
            // 4. Object storage key / relative path (e.g. signatures/xyz.png)
            if (fileStorageService != null) {
                String cleanKey = str.startsWith("/") ? str.substring(1) : str;
                if (cleanKey.contains("?")) {
                    cleanKey = cleanKey.substring(0, cleanKey.indexOf("?"));
                }
                if (cleanKey.startsWith("kltn-docs/")) {
                    cleanKey = cleanKey.substring("kltn-docs/".length());
                }
                try {
                    org.springframework.core.io.Resource res = fileStorageService.loadAsResource(cleanKey);
                    if (res != null && res.exists()) {
                        return res.getInputStream().readAllBytes();
                    }
                } catch (Exception e) {
                    log.warn("Could not load object storage key '{}': {}", cleanKey, e.getMessage());
                }
            }
        } catch (Exception e) {
            log.warn("Could not extract image bytes from value: {}", e.getMessage());
        }
        return null;
    }

    public static String extractObjectKeyFromUrl(String urlStr) {
        if (urlStr == null || urlStr.isBlank()) return null;
        try {
            java.net.URI uri = new java.net.URI(urlStr);
            String path = uri.getPath();
            if (path == null) return null;
            if (path.startsWith("/")) path = path.substring(1);
            if (path.contains("?")) path = path.substring(0, path.indexOf("?"));

            if (path.startsWith("kltn-docs/")) {
                path = path.substring("kltn-docs/".length());
            }

            int sigIdx = path.indexOf("signatures/");
            if (sigIdx >= 0) {
                return path.substring(sigIdx);
            }
            int tmplIdx = path.indexOf("templates/");
            if (tmplIdx >= 0) {
                return path.substring(tmplIdx);
            }
            int genIdx = path.indexOf("generated/");
            if (genIdx >= 0) {
                return path.substring(genIdx);
            }

            int firstSlash = path.indexOf('/');
            if (firstSlash > 0 && firstSlash < path.length() - 1) {
                return path.substring(firstSlash + 1);
            }
            return path;
        } catch (Exception e) {
            return null;
        }
    }

    private static byte[] ensureSupportedPictureBytes(byte[] data) {
        if (data == null || data.length < 4) return data;
        int type = detectPictureType(data);
        if (data[0] == (byte) 0x89 && data[1] == (byte) 0x50 && data[2] == (byte) 0x4E && data[3] == (byte) 0x47) {
            return data;
        }
        if (type == XWPFDocument.PICTURE_TYPE_JPEG || type == XWPFDocument.PICTURE_TYPE_GIF || type == XWPFDocument.PICTURE_TYPE_BMP) {
            return data;
        }
        try {
            java.awt.image.BufferedImage img = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(data));
            if (img != null) {
                java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
                javax.imageio.ImageIO.write(img, "png", out);
                return out.toByteArray();
            }
        } catch (Exception ignored) {}
        return data;
    }

    private static void cleanSubsequentDotRuns(XWPFParagraph paragraph, int startIndex) {
        List<XWPFRun> runs = paragraph.getRuns();
        for (int i = runs.size() - 1; i >= startIndex; i--) {
            XWPFRun run = runs.get(i);
            String txt = run.text();
            if (txt == null || txt.isEmpty()) txt = run.toString();
            if (txt != null && isDotLinePattern(txt)) {
                paragraph.removeRun(i);
            }
        }
    }

    private static String stripAccents(String s) {
        if (s == null) return "";
        String normalized = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD);
        return normalized.replaceAll("\\p{M}", "").replace("đ", "d").replace("Đ", "D");
    }

    private static Object lookupValue(Map<String, Object> data, String key) {
        if (data == null || key == null) return null;
        if (data.containsKey(key)) return data.get(key);

        for (Map.Entry<String, Object> entry : data.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(key)) return entry.getValue();
            String norm1 = stripAccents(entry.getKey()).toLowerCase().replaceAll("[^a-z0-9]", "");
            String norm2 = stripAccents(key).toLowerCase().replaceAll("[^a-z0-9]", "");
            if (!norm1.isEmpty() && norm1.equals(norm2)) return entry.getValue();
        }
        return null;
    }

    private static boolean isDotLinePattern(String text) {
        if (text == null) return false;
        String trimmed = text.trim();
        if (trimmed.length() < 2) return false;
        return trimmed.matches("^[\\.\\_\\-\\s]+$") &&
                (trimmed.contains("..") || trimmed.contains("__") || trimmed.contains("--") || trimmed.length() >= 3);
    }

    private static int findDotLineStart(String text) {
        if (text == null) return -1;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("([\\.\\_]{2,}|(?:\\.\\s){2,}\\.)").matcher(text);
        if (m.find()) {
            return m.start();
        }
        return -1;
    }

    @SuppressWarnings("unchecked")
    private static void applyTableFieldToDoc(XWPFDocument doc, TemplateField field, Map<String, Object> data) {
        if (field.getTableIndex() == null || field.getTableRowIndex() == null) return;
        Object value = data.get(field.getFieldKey());
        if (value == null) return;

        List<Map<String, Object>> rows = null;
        tools.jackson.databind.ObjectMapper mapper = new tools.jackson.databind.ObjectMapper();
        if (value instanceof List) {
            try {
                rows = mapper.convertValue(value, new tools.jackson.core.type.TypeReference<>() {});
            } catch (Exception e) {
                return;
            }
        } else if (value instanceof String) {
            try {
                rows = mapper.readValue((String) value, new tools.jackson.core.type.TypeReference<>() {});
            } catch (Exception e) {
                return;
            }
        } else {
            return;
        }

        if (rows == null || rows.isEmpty()) return;

        List<String> colKeys = new java.util.ArrayList<>();
        if (field.getTableColumns() != null) {
            try {
                List<Map<String, Object>> cols = mapper.readValue(
                        field.getTableColumns(), new tools.jackson.core.type.TypeReference<>() {});
                cols.forEach(c -> colKeys.add((String) c.get("key")));
            } catch (Exception e) {
                log.warn("Failed to parse tableColumns for field {}", field.getFieldKey());
            }
        }

        List<XWPFTable> tables = doc.getTables();
        if (field.getTableIndex() >= tables.size()) return;
        XWPFTable table = tables.get(field.getTableIndex());
        int targetRowIdx = field.getTableRowIndex();
        XWPFTableRow sampleRow = table.getRow(targetRowIdx);
        if (sampleRow == null) return;

        int insertPos = targetRowIdx + 1;
        for (Map<String, Object> rowData : rows) {
            XWPFTableRow newRow = table.insertNewTableRow(insertPos++);
            if (sampleRow.getCtRow().isSetTrPr()) {
                newRow.getCtRow().setTrPr((CTTrPr) sampleRow.getCtRow().getTrPr().copy());
            }
            List<XWPFTableCell> sampleCells = sampleRow.getTableCells();
            for (int ci = 0; ci < sampleCells.size(); ci++) {
                XWPFTableCell sampleCell = sampleCells.get(ci);
                XWPFTableCell newCell = newRow.createCell();
                if (sampleCell.getCTTc().isSetTcPr()) {
                    newCell.getCTTc().setTcPr((CTTcPr) sampleCell.getCTTc().getTcPr().copy());
                }
                String key = ci < colKeys.size() ? colKeys.get(ci) : String.valueOf(ci);
                Object cellVal = rowData.get(key);
                String cellText = cellVal != null ? cellVal.toString() : "";
                newCell.setText(cellText);
                if (!sampleCell.getParagraphs().isEmpty() && !sampleCell.getParagraphs().get(0).getRuns().isEmpty()) {
                    XWPFRun sampleRun = sampleCell.getParagraphs().get(0).getRuns().get(0);
                    if (!newCell.getParagraphs().isEmpty() && !newCell.getParagraphs().get(0).getRuns().isEmpty()) {
                        XWPFRun newRun = newCell.getParagraphs().get(0).getRuns().get(0);
                        applyRunFontFormatting(newRun, sampleRun, sampleCell.getParagraphs().get(0));
                    }
                }
            }
        }
        table.removeRow(targetRowIdx);
    }

    @SuppressWarnings("unchecked")
    public static void applyMultiRowTablesToDoc(XWPFDocument doc, List<TemplateField> allFields, Map<String, Object> data) {
        if (doc == null || allFields == null || data == null) return;

        // Group non-TABLE, non-IMAGE fields by their tableIndex (IMAGE fields are standalone signatures, never table rows)
        Map<Integer, List<TemplateField>> tableMap = new HashMap<>();
        for (TemplateField f : allFields) {
            if (f.getTableIndex() != null && f.getTableIndex() >= 0
                    && f.getDataType() != TemplateFieldDataType.TABLE
                    && f.getDataType() != TemplateFieldDataType.IMAGE) {
                boolean isLayout = false;
                if (f.getTableColumns() != null) {
                    String tc = f.getTableColumns().toLowerCase();
                    if (tc.contains("islayouttable") || tc.contains("isscalar")) {
                        isLayout = true;
                    }
                }
                // Safety guard: Layout tables (letterhead Table 0 or signature tables at bottom) are never multi-row data tables
                if (!isLayout && f.getTableIndex() < doc.getTables().size()) {
                    XWPFTable targetT = doc.getTables().get(f.getTableIndex());
                    if (isLayoutTable(targetT)) {
                        isLayout = true;
                    }
                }
                if (!isLayout) {
                    tableMap.computeIfAbsent(f.getTableIndex(), k -> new ArrayList<>()).add(f);
                }
            }
        }

        List<XWPFTable> tables = doc.getTables();
        tools.jackson.databind.ObjectMapper mapper = new tools.jackson.databind.ObjectMapper();

        int userTableSeq = 1;
        for (Map.Entry<Integer, List<TemplateField>> entry : tableMap.entrySet()) {
            int tIdx = entry.getKey();
            List<TemplateField> colFields = entry.getValue();
            int currentSeq = userTableSeq++;

            if (tIdx >= tables.size()) continue;

            // Look for multi-row data with keys:
            // "table_" + tIdx, "bang_" + currentSeq, "bang_" + (tIdx + 1), "table_" + currentSeq
            Object rowsRaw = data.get("table_" + tIdx);
            if (rowsRaw == null) rowsRaw = data.get("bang_" + currentSeq);
            if (rowsRaw == null) rowsRaw = data.get("bang_" + (tIdx + 1));
            if (rowsRaw == null) rowsRaw = data.get("table_" + currentSeq);
            if (rowsRaw == null) {
                for (TemplateField cf : colFields) {
                    Object val = data.get(cf.getFieldKey());
                    if (val instanceof List || (val instanceof String && ((String) val).trim().startsWith("["))) {
                        rowsRaw = val;
                        break;
                    }
                }
            }

            if (rowsRaw == null) continue;

            List<Map<String, Object>> rows = null;
            if (rowsRaw instanceof List) {
                try {
                    rows = mapper.convertValue(rowsRaw, new tools.jackson.core.type.TypeReference<>() {});
                } catch (Exception ignored) {}
            } else if (rowsRaw instanceof String) {
                try {
                    rows = mapper.readValue((String) rowsRaw, new tools.jackson.core.type.TypeReference<>() {});
                } catch (Exception ignored) {}
            }

            if (rows == null || rows.isEmpty()) continue;

            XWPFTable table = tables.get(tIdx);
            int targetRowIdx = 1;
            if (!colFields.isEmpty() && colFields.get(0).getTableRowIndex() != null && colFields.get(0).getTableRowIndex() > 0) {
                targetRowIdx = colFields.get(0).getTableRowIndex();
            }
            if (targetRowIdx >= table.getRows().size()) {
                targetRowIdx = table.getRows().size() > 1 ? 1 : 0;
            }

            XWPFTableRow sampleRow = table.getRow(targetRowIdx);
            if (sampleRow == null) continue;

            // Map each column cell to its matching field key
            List<String> colKeys = new ArrayList<>();
            for (int ci = 0; ci < sampleRow.getTableCells().size(); ci++) {
                String cellText = sampleRow.getCell(ci).getText();
                String matchedKey = null;
                for (TemplateField cf : colFields) {
                    if (cellText.contains("[" + cf.getFieldKey() + "]") || cellText.contains(cf.getFieldKey())) {
                        matchedKey = cf.getFieldKey();
                        break;
                    }
                }
                if (matchedKey == null && ci < colFields.size()) {
                    matchedKey = colFields.get(ci).getFieldKey();
                }
                colKeys.add(matchedKey != null ? matchedKey : String.valueOf(ci));
            }

            int insertPos = targetRowIdx + 1;
            for (Map<String, Object> rowData : rows) {
                XWPFTableRow newRow = table.insertNewTableRow(insertPos++);
                if (sampleRow.getCtRow().isSetTrPr()) {
                    newRow.getCtRow().setTrPr((CTTrPr) sampleRow.getCtRow().getTrPr().copy());
                }
                List<XWPFTableCell> sampleCells = sampleRow.getTableCells();
                for (int ci = 0; ci < sampleCells.size(); ci++) {
                    XWPFTableCell sampleCell = sampleCells.get(ci);
                    XWPFTableCell newCell = newRow.createCell();
                    if (sampleCell.getCTTc().isSetTcPr()) {
                        newCell.getCTTc().setTcPr((CTTcPr) sampleCell.getCTTc().getTcPr().copy());
                    }
                    String key = ci < colKeys.size() ? colKeys.get(ci) : String.valueOf(ci);
                    Object cellVal = rowData.get(key);
                    if (cellVal == null) {
                        for (Map.Entry<String, Object> re : rowData.entrySet()) {
                            if (re.getKey().equalsIgnoreCase(key) || re.getKey().equalsIgnoreCase("[" + key + "]")) {
                                cellVal = re.getValue();
                                break;
                            }
                        }
                    }
                    // Fallback 1: match by colFields key or label
                    if (cellVal == null && ci < colFields.size()) {
                        TemplateField cf = colFields.get(ci);
                        cellVal = rowData.get(cf.getFieldKey());
                        if (cellVal == null && cf.getLabel() != null) cellVal = rowData.get(cf.getLabel());
                        if (cellVal == null && cf.getLabel() != null) {
                            for (Map.Entry<String, Object> re : rowData.entrySet()) {
                                if (re.getKey().toLowerCase().contains(cf.getLabel().toLowerCase().trim())) {
                                    cellVal = re.getValue();
                                    break;
                                }
                            }
                        }
                    }
                    // Fallback 2: match by column indices
                    if (cellVal == null) cellVal = rowData.get("col_" + ci);
                    if (cellVal == null) cellVal = rowData.get("cot_" + (ci + 1));
                    if (cellVal == null) cellVal = rowData.get(String.valueOf(ci));
                    // Fallback 3: positional value from rowData.values()
                    if (cellVal == null && ci < rowData.size()) {
                        int curI = 0;
                        for (Object v : rowData.values()) {
                            if (curI == ci) {
                                cellVal = v;
                                break;
                            }
                            curI++;
                        }
                    }
                    String cellText = cellVal != null ? cellVal.toString() : "";

                    // Maintain paragraph styling (alignment, spacing, line height) from sampleCell
                    XWPFParagraph newPara = newCell.getParagraphs().isEmpty() ? newCell.addParagraph() : newCell.getParagraphs().get(0);
                    if (!sampleCell.getParagraphs().isEmpty()) {
                        XWPFParagraph samplePara = sampleCell.getParagraphs().get(0);
                        if (samplePara.getCTP().isSetPPr()) {
                            newPara.getCTP().setPPr((org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPPr) samplePara.getCTP().getPPr().copy());
                        }
                    }

                    XWPFRun newRun = newPara.createRun();
                    newRun.setText(cellText);

                    if (!sampleCell.getParagraphs().isEmpty() && !sampleCell.getParagraphs().get(0).getRuns().isEmpty()) {
                        XWPFRun sampleRun = sampleCell.getParagraphs().get(0).getRuns().get(0);
                        applyRunFontFormatting(newRun, sampleRun, sampleCell.getParagraphs().get(0));
                    } else if (table.getRows().size() > 0 && !table.getRow(0).getTableCells().isEmpty()) {
                        int hCi = Math.min(ci, table.getRow(0).getTableCells().size() - 1);
                        XWPFTableCell hCell = table.getRow(0).getCell(hCi);
                        if (!hCell.getParagraphs().isEmpty() && !hCell.getParagraphs().get(0).getRuns().isEmpty()) {
                            XWPFRun hRun = hCell.getParagraphs().get(0).getRuns().get(0);
                            double hSz = hRun.getFontSizeAsDouble() != null ? hRun.getFontSizeAsDouble() : 12.0;
                            newRun.setFontSize(hSz);
                            newRun.setFontFamily(hRun.getFontFamily() != null ? hRun.getFontFamily() : "Times New Roman");
                        } else {
                            newRun.setFontSize(12.0);
                            newRun.setFontFamily("Times New Roman");
                        }
                    } else {
                        newRun.setFontSize(12.0);
                        newRun.setFontFamily("Times New Roman");
                    }
                }
            }

            // Remove the sample template row only if it is NOT the header row (index 0)
            if (targetRowIdx > 0 && targetRowIdx < table.getRows().size()) {
                table.removeRow(targetRowIdx);
            }

            // Remove consumed keys from data so subsequent scalar replacement won't touch them
            for (TemplateField cf : colFields) {
                data.remove(cf.getFieldKey());
            }
        }
    }

    public static class InlineStyle {
        public boolean bold = false;
        public boolean italic = false;
        public boolean underline = false;
        public boolean strike = false;
        public boolean subscript = false;
        public boolean superscript = false;
        public boolean preserveWhitespace = false;
        public String color = null;
        public String backgroundColor = null;
        public String font = "Times New Roman";
        public Double fontSize = 13.0;

        public InlineStyle copy() {
            InlineStyle s = new InlineStyle();
            s.bold = this.bold;
            s.italic = this.italic;
            s.underline = this.underline;
            s.strike = this.strike;
            s.subscript = this.subscript;
            s.superscript = this.superscript;
            s.preserveWhitespace = this.preserveWhitespace;
            s.color = this.color;
            s.backgroundColor = this.backgroundColor;
            s.font = this.font;
            s.fontSize = this.fontSize;
            return s;
        }
    }

    public static class SimpleHtmlNode {
        public String tag; // null if text node
        public String text;
        public Map<String, String> attributes = new java.util.LinkedHashMap<>();
        public List<SimpleHtmlNode> children = new ArrayList<>();
        public SimpleHtmlNode parent;

        public boolean isText() { return tag == null; }

        public String getAttr(String name) {
            return attributes.getOrDefault(name.toLowerCase(), "");
        }

        public String allText() {
            if (isText()) return text != null ? text : "";
            StringBuilder sb = new StringBuilder();
            for (SimpleHtmlNode child : children) {
                sb.append(child.allText());
            }
            return sb.toString();
        }

        public List<SimpleHtmlNode> findByTag(String targetTag) {
            List<SimpleHtmlNode> result = new ArrayList<>();
            findTagsRecursive(this, targetTag.toLowerCase(), result);
            return result;
        }

        public SimpleHtmlNode findFirstByTag(String targetTag) {
            List<SimpleHtmlNode> list = findByTag(targetTag);
            return list.isEmpty() ? null : list.get(0);
        }

        private static void findTagsRecursive(SimpleHtmlNode node, String targetTag, List<SimpleHtmlNode> result) {
            if (!node.isText() && targetTag.equalsIgnoreCase(node.tag)) {
                result.add(node);
            }
            for (SimpleHtmlNode child : node.children) {
                findTagsRecursive(child, targetTag, result);
            }
        }

        public SimpleHtmlNode findFirstByClass(String className) {
            return findFirstByClassRecursive(this, className.toLowerCase());
        }

        private static SimpleHtmlNode findFirstByClassRecursive(SimpleHtmlNode node, String className) {
            if (!node.isText() && node.getAttr("class").toLowerCase().contains(className)) {
                return node;
            }
            for (SimpleHtmlNode child : node.children) {
                SimpleHtmlNode found = findFirstByClassRecursive(child, className);
                if (found != null) return found;
            }
            return null;
        }

        public String innerHtml() {
            StringBuilder sb = new StringBuilder();
            for (SimpleHtmlNode child : children) {
                child.appendHtml(sb);
            }
            return sb.toString();
        }

        public void appendHtml(StringBuilder sb) {
            if (isText()) {
                sb.append(escapeHtml(text));
                return;
            }
            sb.append("<").append(tag);
            for (Map.Entry<String, String> e : attributes.entrySet()) {
                sb.append(" ").append(e.getKey()).append("=\"").append(escapeHtml(e.getValue())).append("\"");
            }
            sb.append(">");
            for (SimpleHtmlNode child : children) {
                child.appendHtml(sb);
            }
            sb.append("</").append(tag).append(">");
        }
    }

    public static SimpleHtmlNode parseSimpleHtml(String html) {
        SimpleHtmlNode root = new SimpleHtmlNode();
        root.tag = "root";
        if (html == null || html.isBlank()) return root;

        String cleanHtml = html.replaceAll("(?s)<!--.*?-->", "")
                               .replaceAll("(?si)<script.*?>.*?</script>", "")
                               .replaceAll("(?si)<style.*?>.*?</style>", "");

        Pattern tokenPattern = Pattern.compile("<(/?)(\\w+)([^>]*)>|([^<]+)", Pattern.DOTALL);
        Matcher matcher = tokenPattern.matcher(cleanHtml);

        SimpleHtmlNode current = root;

        while (matcher.find()) {
            String isClose = matcher.group(1);
            String tagName = matcher.group(2);
            String attrString = matcher.group(3);
            String textContent = matcher.group(4);

            if (textContent != null) {
                if (!textContent.isEmpty()) {
                    SimpleHtmlNode textNode = new SimpleHtmlNode();
                    textNode.text = unescapeHtml(textContent);
                    textNode.parent = current;
                    current.children.add(textNode);
                }
            } else if (tagName != null) {
                tagName = tagName.toLowerCase();
                boolean isClosing = "/".equals(isClose);
                boolean isSelfClosing = attrString != null && attrString.trim().endsWith("/");

                if (isClosing) {
                    SimpleHtmlNode p = current;
                    while (p != null && p != root && !tagName.equals(p.tag)) {
                        p = p.parent;
                    }
                    if (p != null && p != root && tagName.equals(p.tag)) {
                        current = p.parent;
                    }
                } else {
                    SimpleHtmlNode el = new SimpleHtmlNode();
                    el.tag = tagName;
                    el.parent = current;
                    if (attrString != null) {
                        parseAttributes(attrString, el.attributes);
                    }
                    current.children.add(el);

                    boolean isVoid = isSelfClosing || tagName.equals("br") || tagName.equals("img") || tagName.equals("hr") || tagName.equals("input");
                    if (!isVoid) {
                        current = el;
                    }
                }
            }
        }
        return root;
    }

    private static void parseAttributes(String attrString, Map<String, String> attrs) {
        Pattern p = Pattern.compile("([a-zA-Z0-9_-]+)(?:\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s>]+)))?");
        Matcher m = p.matcher(attrString);
        while (m.find()) {
            String key = m.group(1).toLowerCase();
            String val = m.group(2) != null ? m.group(2) : (m.group(3) != null ? m.group(3) : (m.group(4) != null ? m.group(4) : ""));
            attrs.put(key, val);
        }
    }

    private static String escapeHtml(String text) {
        if (text == null || text.isEmpty()) return "";
        return text.replace("&", "&amp;")
                   .replace("<", "&lt;")
                   .replace(">", "&gt;")
                   .replace("\"", "&quot;");
    }

    private static String unescapeHtml(String text) {
        if (text == null || text.isEmpty()) return text;
        String s = text.replace("&nbsp;", "\u00A0")
                       .replace("&amp;", "&")
                       .replace("&lt;", "<")
                       .replace("&gt;", ">")
                       .replace("&quot;", "\"")
                       .replace("&#39;", "'")
                       .replace("&apos;", "'")
                       .replace("&#9;", "\t")
                       .replace("&#09;", "\t")
                       .replace("&#160;", "\u00A0");

        if (s.contains("&#")) {
            Matcher m = Pattern.compile("&#(\\d+);").matcher(s);
            StringBuffer sb = new StringBuffer();
            while (m.find()) {
                try {
                    int code = Integer.parseInt(m.group(1));
                    m.appendReplacement(sb, Matcher.quoteReplacement(String.valueOf((char) code)));
                } catch (Exception e) {
                    m.appendReplacement(sb, m.group(0));
                }
            }
            m.appendTail(sb);
            s = sb.toString();
        }
        return s;
    }

    private static void sanitizeBadgesAndPlaceholders(SimpleHtmlNode node) {
        if (node == null || node.isText()) return;

        String className = node.getAttr("class").toLowerCase();
        String idName = node.getAttr("id").toLowerCase();
        String fieldId = node.getAttr("data-field-id");
        String fieldKey = node.getAttr("data-field-key");

        String tagName = node.tag != null ? node.tag.toLowerCase() : "";

        if (tagName.equals("button") ||
            idName.equals("inline-drag-indicator") ||
            className.contains("word-drag-indicator") ||
            className.contains("badge-actions") ||
            className.contains("btn-wrap-options") ||
            className.contains("badge-resize-handle") ||
            className.contains("badge-move-handle") ||
            className.contains("badge-dimension-indicator") ||
            className.contains("table-caption-bar") ||
            className.contains("table-toolbar") ||
            className.contains("btn-nudge") ||
            className.contains("btn-delete-field")) {
            node.tag = null;
            node.text = "";
            node.children.clear();
            return;
        }

        if (className.contains("template-variable-badge") || !fieldId.isEmpty() || !fieldKey.isEmpty()) {
            if (fieldKey.isEmpty()) {
                String txt = node.allText();
                Matcher m = BRACKET_PATTERN.matcher(txt);
                if (m.find()) {
                    fieldKey = m.group(1).trim();
                }
            }
            if (fieldKey.startsWith("BẢNG: ")) {
                fieldKey = fieldKey.substring(6).trim();
            }

            // Check if this badge contains an <img> element (e.g. image variable with signature/image from MinIO)
            SimpleHtmlNode imgChild = node.findFirstByTag("img");
            if (imgChild != null && imgChild.getAttr("src") != null && !imgChild.getAttr("src").isBlank()) {
                // Preserve the <img> element with width/height style and image source
                node.tag = "img";
                node.text = null;
                node.children.clear();
                node.attributes.clear();
                node.attributes.putAll(imgChild.attributes);
                if (node.getAttr("data-field-key").isEmpty() && !fieldKey.isEmpty()) {
                    node.attributes.put("data-field-key", fieldKey);
                }
                return;
            }

            if (!fieldKey.isEmpty()) {
                node.tag = null;
                node.text = "[" + fieldKey + "]";
                node.children.clear();
                return;
            } else {
                node.tag = null;
                node.text = "";
                node.children.clear();
                return;
            }
        }

        for (SimpleHtmlNode child : new ArrayList<>(node.children)) {
            sanitizeBadgesAndPlaceholders(child);
        }
    }

    private static SimpleHtmlNode findDocumentRoot(SimpleHtmlNode root) {
        SimpleHtmlNode preview = root.findFirstByClass("docx-runs-preview");
        if (preview != null) return preview;
        preview = root.findFirstByClass("docx-preview");
        if (preview != null) return preview;
        List<SimpleHtmlNode> bodies = root.findByTag("body");
        if (!bodies.isEmpty()) return bodies.get(0);
        return root;
    }

    private static void processBlockNode(XWPFDocument doc, SimpleHtmlNode node, FileStorageService fileStorageService) {
        if (node.isText()) {
            if (node.text != null && (node.text.contains("Bấm vào đây để lọc danh sách biến")
                    || node.text.contains("lọc danh sách biến")
                    || (node.text.contains("Bảng ") && node.text.contains("cột × ")))) {
                return;
            }
            if (!node.text.isBlank()) {
                XWPFParagraph p = doc.createParagraph();
                XWPFRun r = p.createRun();
                r.setText(node.text);
                applyRunFont(r, "Times New Roman", 13.0);
            }
            return;
        }

        if ("true".equals(node.getAttr("data-docx-layout"))) return;
        String className = node.getAttr("class").toLowerCase();
        if (className.contains("table-caption-bar") || className.contains("table-toolbar")) {
            return;
        }

        String textContent = node.allText();
        if (textContent.contains("Bấm vào đây để lọc danh sách biến") || textContent.contains("lọc danh sách biến")
                || (textContent.contains("Bảng ") && textContent.contains("cột × ") && textContent.contains("dòng"))) {
            List<SimpleHtmlNode> innerTables = node.findByTag("table");
            for (SimpleHtmlNode tbl : innerTables) {
                syncHtmlTableToDocx(doc, tbl, fileStorageService);
            }
            return;
        }

        String tag = node.tag != null ? node.tag.toLowerCase() : "";
        if (className.contains("docx-page-break") || "true".equalsIgnoreCase(node.getAttr("data-page-break"))
                || "page-break".equalsIgnoreCase(className) || (node.text != null && node.text.contains("[PAGE_BREAK]"))
                || ("span".equals(tag) && node.allText().equals("[PAGE_BREAK]"))) {
            if ("true".equalsIgnoreCase(node.getAttr("data-auto-break"))) {
                return;
            }
            XWPFParagraph breakP = doc.createParagraph();
            breakP.setSpacingBefore(0);
            breakP.setSpacingAfter(0);
            XWPFRun r = breakP.createRun();
            r.addBreak(org.apache.poi.xwpf.usermodel.BreakType.PAGE);
            return;
        }

        if ("table".equals(tag)) {
            ensureTableSeparation(doc);
            syncHtmlTableToDocx(doc, node, fileStorageService);
            return;
        }

        if ("img".equals(tag)) {
            XWPFParagraph p = doc.createParagraph();
            applyParagraphFormatting(p, node);
            InlineStyle defaultStyle = new InlineStyle();
            defaultStyle.font = "Times New Roman";
            defaultStyle.fontSize = 13.0;
            appendNodesToParagraph(p, Collections.singletonList(node), defaultStyle, fileStorageService);
            return;
        }

        if (isDecorativeLineNode(node)) {
            XWPFParagraph lineP = doc.createParagraph();
            lineP.setAlignment(ParagraphAlignment.LEFT);
            lineP.setSpacingBefore(0);
            lineP.setSpacingAfter(60);
            lineP.setSpacingBetween(1.0, LineSpacingRule.AUTO);
            XWPFRun r = lineP.createRun();
            double wPt = getDecorativeLineWidthPt(node);
            addVmlLineToRun(r, wPt, 480.0);
            return;
        }

        if ("ul".equals(tag) || "ol".equals(tag)) {
            boolean isOrdered = "ol".equals(tag);
            String listStyle = node.getAttr("style").toLowerCase();
            String listClass = node.getAttr("class").toLowerCase();
            boolean isDash = listStyle.contains("'-'") || listStyle.contains("\"-\"")
                    || listClass.contains("list-dash") || listClass.contains("dash");

            int counter = 1;
            for (SimpleHtmlNode child : node.children) {
                if ("li".equalsIgnoreCase(child.tag)) {
                    XWPFParagraph p = doc.createParagraph();
                    applyParagraphFormatting(p, child);
                    if (p.getIndentationLeft() == 0) {
                        p.setIndentationLeft(720); // 36pt default indent
                        p.setIndentationHanging(360); // 18pt hanging indent
                    }
                    InlineStyle liStyle = new InlineStyle();
                    liStyle.font = "Times New Roman";
                    liStyle.fontSize = 13.0;
                    parseElementStyle(child, liStyle);

                    String prefix = isDash ? "- " : (isOrdered ? (counter++ + ". ") : "• ");
                    String firstText = child.allText().trim();
                    if (!firstText.startsWith("-") && !firstText.startsWith("•") && !firstText.matches("^\\d+\\..*")) {
                        XWPFRun rMarker = p.createRun();
                        rMarker.setText(prefix);
                        applyRunFont(rMarker, "Times New Roman", 13.0);
                    }
                    appendNodesToParagraph(p, child.children, liStyle, fileStorageService);
                } else {
                    processBlockNode(doc, child, fileStorageService);
                }
            }
            return;
        }

        List<SimpleHtmlNode> innerTables = node.findByTag("table");
        if (!innerTables.isEmpty()) {
            for (SimpleHtmlNode child : node.children) {
                processBlockNode(doc, child, fileStorageService);
            }
            return;
        }

        List<SimpleHtmlNode> decLines = extractDecorativeLines(node);
        if (!decLines.isEmpty()) {
            if (!hasNonWhitespaceText(node)) {
                for (SimpleHtmlNode dl : decLines) {
                    processBlockNode(doc, dl, fileStorageService);
                }
                return;
            }
            removeDecorativeLines(node);
            syncHtmlParaToDocx(doc, node, fileStorageService);
            for (SimpleHtmlNode dl : decLines) {
                processBlockNode(doc, dl, fileStorageService);
            }
            return;
        }

        if (node.children.stream().anyMatch(child -> child.tag != null
                && (child.tag.equalsIgnoreCase("p") || child.tag.equalsIgnoreCase("div")))) {
            for (SimpleHtmlNode child : node.children) processBlockNode(doc, child, fileStorageService);
            return;
        }
        syncHtmlParaToDocx(doc, node, fileStorageService);
    }

    private static String normalizeInnerHtml(String html) {
        if (html == null) return "";
        return unescapeHtml(html).replaceAll("\\s+", " ").replace("'", "\"").replace("; ", ";").replace(": ", ":").trim();
    }

    private static String normalizeStyle(String style) {
        if (style == null) return "";
        return style.replaceAll("\\s+", " ").replace("; ", ";").replace(": ", ":").trim();
    }

    private static boolean paragraphHasCustomFormatting(SimpleHtmlNode pNode) {
        if (pNode == null) return false;
        String origStyle = pNode.getAttr("data-docx-original-style");
        String currStyle = pNode.getAttr("style");
        String origInnerB64 = pNode.getAttr("data-docx-original-inner");

        if (!origInnerB64.isBlank()) {
            try {
                String origInner = new String(java.util.Base64.getDecoder().decode(origInnerB64), java.nio.charset.StandardCharsets.UTF_8).trim();
                String currInner = pNode.innerHtml().trim();
                boolean innerMatch = origInner.equals(currInner) || normalizeInnerHtml(origInner).equals(normalizeInnerHtml(currInner));
                boolean styleMatch = origStyle.isBlank() || origStyle.equals(currStyle) || normalizeStyle(origStyle).equals(normalizeStyle(currStyle));
                if (innerMatch && styleMatch) {
                    return false;
                }
                return true;
            } catch (Exception ignored) {}
        }
        if (!origStyle.isBlank() && !origStyle.equals(currStyle)) {
            return true;
        }
        return hasFormattedDescendants(pNode);
    }

    public static boolean hasFormattedDescendants(SimpleHtmlNode node) {
        if (node == null || node.isText()) return false;
        String tag = node.tag != null ? node.tag.toLowerCase() : "";
        if ("font".equals(tag) || "b".equals(tag) || "strong".equals(tag) || "i".equals(tag)
                || "em".equals(tag) || "u".equals(tag) || "mark".equals(tag) || "sub".equals(tag) || "sup".equals(tag)) {
            return true;
        }
        String style = node.getAttr("style").toLowerCase();
        if (style.contains("color:") || style.contains("font-family:") || style.contains("font-size:")
                || style.contains("font-weight:") || style.contains("background") || style.contains("text-decoration:")) {
            return true;
        }
        for (SimpleHtmlNode child : node.children) {
            if (hasFormattedDescendants(child)) return true;
        }
        return false;
    }

    public static void applySavedEditorLayout(XWPFDocument doc, String templateKey,
            FileStorageService storage, List<TemplateField> fields) {
        if (storage == null || templateKey == null) return;
        String html;
        try {
            var resource = storage.loadAsResource(templateKey + ".custom.html");
            if (resource == null || !resource.exists()) return;
            try (var stream = resource.getInputStream()) {
                html = new String(stream.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            }
        } catch (Exception missingLayout) {
            log.debug("No saved editor layout for {}", templateKey);
            return;
        }
        syncHtmlToDocx(doc, html, storage, fields);
    }

    public static void syncHtmlToDocx(XWPFDocument doc, String htmlContent) {
        syncHtmlToDocx(doc, htmlContent, null, Collections.emptyList());
    }

    public static void syncHtmlToDocx(XWPFDocument doc, String htmlContent, FileStorageService fileStorageService) {
        syncHtmlToDocx(doc, htmlContent, fileStorageService, Collections.emptyList());
    }

    public static void syncHtmlToDocx(XWPFDocument doc, String htmlContent, FileStorageService fileStorageService, List<TemplateField> fields) {
        if (doc == null || htmlContent == null || htmlContent.isBlank()) return;
        try {
            SimpleHtmlNode soup = parseSimpleHtml(htmlContent);
            if (fields != null && !fields.isEmpty()) {
                Set<String> imageKeys = fields.stream().filter(field -> field.getDataType() == TemplateFieldDataType.IMAGE)
                        .map(TemplateField::getFieldKey).collect(java.util.stream.Collectors.toSet());
                restoreImageFieldTokens(soup, imageKeys);
            }

            // 1. Replace variable badges with clean [fieldKey] text nodes, but preserve <img> tags in image variable badges
            sanitizeBadgesAndPlaceholders(soup);

            // 2. Locate document content container
            SimpleHtmlNode root = findDocumentRoot(soup);

            // 3. Preserve SectPr (page size, margins, header/footer references)
            org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSectPr sectPr = null;
            if (doc.getDocument().getBody().isSetSectPr()) {
                sectPr = (org.openxmlformats.schemas.wordprocessingml.x2006.main.CTSectPr) doc.getDocument().getBody().getSectPr().copy();
            } else {
                sectPr = doc.getDocument().getBody().addNewSectPr();
                org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageSz pageSz = sectPr.addNewPgSz();
                pageSz.setW(java.math.BigInteger.valueOf(11906)); // 210mm A4
                pageSz.setH(java.math.BigInteger.valueOf(16838)); // 297mm A4
                org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPageMar pageMar = sectPr.addNewPgMar();
                pageMar.setTop(java.math.BigInteger.valueOf(1134)); // 2.0cm
                pageMar.setBottom(java.math.BigInteger.valueOf(1134)); // 2.0cm
                pageMar.setLeft(java.math.BigInteger.valueOf(1418)); // 2.5cm
                pageMar.setRight(java.math.BigInteger.valueOf(850)); // 1.5cm
            }

            List<org.openxmlformats.schemas.wordprocessingml.x2006.main.CTP> sourceParagraphs = doc.getParagraphs().stream()
                    .map(paragraph -> (org.openxmlformats.schemas.wordprocessingml.x2006.main.CTP) paragraph.getCTP().copy()).toList();
            List<org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTbl> sourceTables = doc.getTables().stream()
                    .map(table -> (org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTbl) table.getCTTbl().copy()).toList();

            // 4. Clear existing body elements
            while (doc.getBodyElements().size() > 0) {
                doc.removeBodyElement(0);
            }

            // 5. Populate body elements from HTML in order
            boolean pendingPageBreak = false;
            for (SimpleHtmlNode child : root.children) {
                if (child.getAttr("class").contains("docx-page-break")
                        || "true".equals(child.getAttr("data-page-break"))) {
                    if (!"true".equals(child.getAttr("data-auto-break")) && !"true".equals(child.getAttr("data-source-break"))) pendingPageBreak = true;
                    continue;
                }
                int bodyIndex = doc.getBodyElements().size();
                processBlockNode(doc, child, fileStorageService);
                if (pendingPageBreak && doc.getBodyElements().size() > bodyIndex) {
                    IBodyElement first = doc.getBodyElements().get(bodyIndex);
                    if (first instanceof XWPFParagraph paragraph) {
                        paragraph.setPageBreak(true);
                        pendingPageBreak = false;
                    } else if (first instanceof XWPFTable table && !table.getRows().isEmpty()) {
                        table.getRow(0).getCell(0).getParagraphs().get(0).setPageBreak(true);
                        pendingPageBreak = false;
                    }
                }
            }

            // Restore original CTP for untouched paragraphs to maintain exact OpenXML fidelity

            List<SimpleHtmlNode> htmlParas = new ArrayList<>();
            collectBodyParagraphNodes(root, htmlParas);

            for (int i = 0; i < Math.min(htmlParas.size(), doc.getParagraphs().size()); i++) {

                SimpleHtmlNode pNode = htmlParas.get(i);

                String srcPStr = pNode.getAttr("data-docx-source-p");

                if (srcPStr.isBlank()) srcPStr = pNode.getAttr("data-p");

                int srcIdx = -1;

                try {

                    if (!srcPStr.isBlank()) srcIdx = Integer.parseInt(srcPStr);

                } catch (Exception ignored) {}

                if (srcIdx < 0 && htmlParas.size() == sourceParagraphs.size()) {

                    srcIdx = i;

                }

                if (srcIdx >= 0 && srcIdx < sourceParagraphs.size()) {

                    var originalCTP = sourceParagraphs.get(srcIdx);

                    XWPFParagraph currP = doc.getParagraphs().get(i);

                    String origText = originalCTP.xmlText().replaceAll("<[^>]+>", "");

                    if (!paragraphHasCustomFormatting(pNode) && currP.getText().equals(origText)) {

                        // Replacing CTP invalidates POI's cached XWPFRun objects. Rebuild
                        // simple runs through POI so later replacement and saves stay valid.
                        if (originalCTP.sizeOfHyperlinkArray() == 0) {
                            while (!currP.getRuns().isEmpty()) currP.removeRun(0);
                            if (originalCTP.isSetPPr()) currP.getCTP().setPPr(originalCTP.getPPr());
                            for (var sourceRun : originalCTP.getRList()) currP.createRun().getCTR().set(sourceRun);
                        }

                    }

                }

            }
            List<SimpleHtmlNode> htmlTables = root.findByTag("table");
            for (int i = 0; i < Math.min(htmlTables.size(), doc.getTables().size()); i++) {
                SimpleHtmlNode node = htmlTables.get(i);
                if (!node.getAttr("data-docx-original-style").equals(node.getAttr("style"))) continue;
                if (node.findByTag("td").stream().anyMatch(cell ->
                        !cell.getAttr("data-docx-original-style").equals(cell.getAttr("style"))
                        || hasFormattedDescendants(cell))) continue;
                try {
                    int index = Integer.parseInt(node.getAttr("data-docx-source-t").isBlank() ? node.getAttr("data-t") : node.getAttr("data-docx-source-t"));
                    if (index < 0 || index >= sourceTables.size()) continue;
                    var original = sourceTables.get(index);
                    var target = doc.getTables().get(i).getCTTbl();
                    if (original.sizeOfTrArray() != target.sizeOfTrArray()) continue;
                    boolean sameShape = true;
                    for (int row = 0; row < target.sizeOfTrArray(); row++) {
                        if (original.getTrArray(row).sizeOfTcArray() != target.getTrArray(row).sizeOfTcArray()) sameShape = false;
                    }
                    if (!sameShape) continue;
                    target.setTblPr(original.getTblPr());
                    target.setTblGrid(original.getTblGrid());
                    for (int row = 0; row < target.sizeOfTrArray(); row++) {
                        if (original.getTrArray(row).isSetTrPr()) target.getTrArray(row).setTrPr(original.getTrArray(row).getTrPr());
                        for (int cell = 0; cell < target.getTrArray(row).sizeOfTcArray(); cell++) {
                            var originalCell = original.getTrArray(row).getTcArray(cell);
                            if (originalCell.isSetTcPr()) target.getTrArray(row).getTcArray(cell).setTcPr(originalCell.getTcPr());
                        }
                    }
                } catch (NumberFormatException ignored) {
                    // New user-created tables have no source index.
                }
            }

            // Ensure at least one paragraph exists
            if (doc.getParagraphs().isEmpty() && doc.getTables().isEmpty()) {
                doc.createParagraph();
            }

            // 6. Restore SectPr
            if (sectPr != null) {
                doc.getDocument().getBody().setSectPr(sectPr);
            }

            // Preserve Word line layout when editable HTML contains soft returns.
            var settings = doc.getSettings().getCTSettings();
            var compat = settings.isSetCompat() ? settings.getCompat() : settings.addNewCompat();
            if (!compat.isSetDoNotExpandShiftReturn()) compat.addNewDoNotExpandShiftReturn();
            for (XWPFParagraph paragraph : doc.getParagraphs()) normalizeUnusedNumberingLeaders(paragraph);
            // Variable values are applied only during generation. Embedding configured
            // signatures here consumes their anchor token and bakes stale positions
            // into the reusable template before form data has expanded the document.

            log.info("Synced HTML edits into docx ({} paragraphs, {} tables)",
                    doc.getParagraphs().size(), doc.getTables().size());
        } catch (Throwable e) {
            log.error("Failed to sync HTML into docx: {}", e.getMessage(), e);
        }
    }

    private static void restoreImageFieldTokens(SimpleHtmlNode node, Set<String> imageKeys) {
        if (node.isText()) return;
        String key = node.getAttr("data-field-key");
        if (imageKeys.contains(key)) {
            node.tag = null;
            node.text = "[" + key + "]";
            node.children.clear();
            node.attributes.clear();
            return;
        }
        for (SimpleHtmlNode child : node.children) restoreImageFieldTokens(child, imageKeys);
    }

    private static void collectBodyParagraphNodes(SimpleHtmlNode node, List<SimpleHtmlNode> result) {
        for (SimpleHtmlNode child : node.children) {
            if ("table".equalsIgnoreCase(child.tag)) continue;
            if ("p".equalsIgnoreCase(child.tag)) result.add(child);
            else collectBodyParagraphNodes(child, result);
        }
    }

    private static void normalizeUnusedNumberingLeaders(XWPFParagraph paragraph) {
        if (paragraph.getNumID() == null || !paragraph.getCTP().isSetPPr()
                || !paragraph.getCTP().getPPr().isSetTabs()) return;
        // A trailing empty form tab is not title content. Keeping it also lets the
        // automatic numbering suffix select a dotted stop before the title.
        var runs = paragraph.getRuns();
        for (int i = runs.size() - 1; i >= 0; i--) {
            var run = runs.get(i);
            if (!run.text().replace("\t", "").isBlank() || hasRunGraphics(run)) break;
            while (run.getCTR().sizeOfTabArray() > 0) run.getCTR().removeTab(0);
        }
        var tabs = paragraph.getCTP().getPPr().getTabs();
        if (paragraph.getRuns().stream().anyMatch(run -> run.getCTR().sizeOfTabArray() > 0)) {
            // Keep intentional form fill leaders, but give the numbering suffix its
            // own plain stop so it cannot jump to the far-right dotted stop.
            int position = Math.max(720, Math.max(0, paragraph.getIndentationLeft())
                    + Math.max(0, paragraph.getIndentationFirstLine()) + 360);
            boolean hasLeader = tabs.getTabList().stream().anyMatch(tab -> tab.isSetLeader());
            boolean hasEarlyStop = tabs.getTabList().stream().anyMatch(tab -> tab.getVal() != org.openxmlformats.schemas.wordprocessingml.x2006.main.STTabJc.CLEAR
                    && !tab.isSetLeader() && ((Number) tab.getPos()).intValue() <= position);
            if (hasLeader && !hasEarlyStop) {
                var stop = tabs.insertNewTab(0);
                stop.setVal(org.openxmlformats.schemas.wordprocessingml.x2006.main.STTabJc.LEFT);
                stop.setPos(java.math.BigInteger.valueOf(position));
            }
            return;
        }
        // Word's implicit numbering tab must not consume an unused form leader.
        // Explicit content tabs still retain their original leader stops.
        for (int i = tabs.sizeOfTabArray() - 1; i >= 0; i--) {
            if (tabs.getTabArray(i).isSetLeader()) tabs.removeTab(i);
        }
    }

    private static boolean sameHtmlNodes(List<SimpleHtmlNode> left, List<SimpleHtmlNode> right) {
        if (left.size() != right.size()) return false;
        for (int i = 0; i < left.size(); i++) {
            SimpleHtmlNode a = left.get(i), b = right.get(i);
            if (!java.util.Objects.equals(a.tag, b.tag) || !java.util.Objects.equals(a.text, b.text)
                    || !a.attributes.equals(b.attributes) || !sameHtmlNodes(a.children, b.children)) return false;
        }
        return true;
    }

    private static void syncHtmlParaToDocx(XWPFDocument doc, SimpleHtmlNode el) {
        syncHtmlParaToDocx(doc, el, null);
    }

    private static void syncHtmlParaToDocx(XWPFDocument doc, SimpleHtmlNode el, FileStorageService fileStorageService) {
        XWPFParagraph p = doc.createParagraph();
        applyParagraphFormatting(p, el);
        InlineStyle defaultStyle = new InlineStyle();
        defaultStyle.font = "Times New Roman";
        defaultStyle.fontSize = 13.0;
        parseElementStyle(el, defaultStyle);
        if (defaultStyle.fontSize == null || defaultStyle.fontSize <= 0) {
            defaultStyle.fontSize = 13.0;
        }
        if (defaultStyle.font == null || defaultStyle.font.isBlank()) {
            defaultStyle.font = "Times New Roman";
        }
        appendNodesToParagraph(p, el.children, defaultStyle, fileStorageService);
    }

    private static void applyParagraphFormatting(XWPFParagraph p, SimpleHtmlNode el) {
        String originalProperties = el.getAttr("data-docx-ppr");
        if (!originalProperties.isBlank()) {
            try {
                String xml = new String(java.util.Base64.getDecoder().decode(originalProperties), java.nio.charset.StandardCharsets.UTF_8);
                p.getCTP().setPPr(org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPPr.Factory.parse(xml));
                if (!el.getAttr("data-docx-original-style").isBlank()
                        && el.getAttr("data-docx-original-style").equals(el.getAttr("style"))) {
                    String s = el.getAttr("style").toLowerCase();
                    if (s.contains("text-align: right") && p.getAlignment() != ParagraphAlignment.RIGHT) {
                        p.setAlignment(ParagraphAlignment.RIGHT);
                    } else if (s.contains("text-align: center") && p.getAlignment() != ParagraphAlignment.CENTER) {
                        p.setAlignment(ParagraphAlignment.CENTER);
                    }
                    return;
                }
            } catch (Exception e) {
                log.warn("Could not restore paragraph properties", e);
            }
        }
        String tag = el.tag != null ? el.tag.toLowerCase() : "";
        String className = el.getAttr("class").toLowerCase();
        String styleAttr = el.getAttr("style").toLowerCase();

        p.setSpacingBefore(0);
        p.setSpacingAfter(0);
        p.setSpacingBetween(1.15, LineSpacingRule.AUTO);

        if (styleAttr.contains("line-height:")) {
            Matcher m = Pattern.compile("line-height:\\s*([0-9.]+)(pt|px)?").matcher(styleAttr);
            if (m.find()) {
                double value = Double.parseDouble(m.group(1));
                if (value > 0) {
                    if (m.group(2) == null) p.setSpacingBetween(value, LineSpacingRule.AUTO);
                    else p.setSpacingBetween(value * ("px".equals(m.group(2)) ? 0.75 : 1.0), LineSpacingRule.EXACT);
                }
            }
        }

        if (styleAttr.contains("text-align: center") || styleAttr.contains("text-align:center")
                || tag.equals("th") || className.contains("text-center")) {
            p.setAlignment(ParagraphAlignment.CENTER);
        } else if (styleAttr.contains("text-align: right") || styleAttr.contains("text-align:right")
                || className.contains("text-right")) {
            p.setAlignment(ParagraphAlignment.RIGHT);
        } else if (styleAttr.contains("text-align: justify") || styleAttr.contains("text-align:justify")
                || className.contains("text-justify")) {
            p.setAlignment(ParagraphAlignment.BOTH);
        } else if (styleAttr.contains("text-align: left") || styleAttr.contains("text-align:left")
                || className.contains("text-left")) {
            p.setAlignment(ParagraphAlignment.LEFT);
        }

        if (tag.equals("h1") || className.contains("docx-heading-1") || className.contains("heading 1")) {
            try { p.setStyle("Heading 1"); } catch (Exception ignored) {}
        } else if (tag.equals("h2") || className.contains("docx-heading-2") || className.contains("heading 2")) {
            try { p.setStyle("Heading 2"); } catch (Exception ignored) {}
        } else if (tag.equals("h3") || className.contains("docx-heading-3") || className.contains("heading 3")) {
            try { p.setStyle("Heading 3"); } catch (Exception ignored) {}
        }

        if (styleAttr.contains("margin-top:")) {
            Matcher m = Pattern.compile("margin-top:\\s*([0-9.]+)(pt|px)").matcher(styleAttr);
            if (m.find()) {
                double val = Double.parseDouble(m.group(1));
                p.setSpacingBefore((int) Math.round(val * ("px".equals(m.group(2)) ? 15 : 20)));
            }
        }
        if (styleAttr.contains("margin-bottom:")) {
            Matcher m = Pattern.compile("margin-bottom:\\s*([0-9.]+)(pt|px)").matcher(styleAttr);
            if (m.find()) {
                double val = Double.parseDouble(m.group(1));
                p.setSpacingAfter((int) Math.round(val * ("px".equals(m.group(2)) ? 15 : 20)));
            }
        }
        if (styleAttr.contains("margin-left:")) {
            Matcher m = Pattern.compile("margin-left:\\s*([0-9.]+)(pt|px)?").matcher(styleAttr);
            if (m.find()) {
                double val = Double.parseDouble(m.group(1));
                String unit = m.group(2);
                int dxa = "px".equalsIgnoreCase(unit) ? (int) Math.round(val * 15.0) : (int) Math.round(val * 20.0);
                p.setIndentationLeft(dxa);
                if (dxa == 0 && p.getCTP().isSetPPr() && p.getCTP().getPPr().isSetInd()) {
                    org.openxmlformats.schemas.wordprocessingml.x2006.main.CTInd ind = p.getCTP().getPPr().getInd();
                    if (ind.isSetLeft()) ind.unsetLeft();
                    if (ind.isSetHanging()) ind.unsetHanging();
                    if (ind.isSetFirstLine()) ind.unsetFirstLine();
                }
            }
        } else if (!originalProperties.isBlank() && !el.getAttr("data-docx-original-style").equals(el.getAttr("style"))) {
            p.setIndentationLeft(0);
            if (p.getCTP().isSetPPr() && p.getCTP().getPPr().isSetInd()) {
                org.openxmlformats.schemas.wordprocessingml.x2006.main.CTInd ind = p.getCTP().getPPr().getInd();
                if (ind.isSetLeft()) ind.unsetLeft();
                if (ind.isSetHanging()) ind.unsetHanging();
            }
        }
        if (styleAttr.contains("margin-right:")) {
            Matcher m = Pattern.compile("margin-right:\\s*([0-9.]+)(pt|px)").matcher(styleAttr);
            if (m.find()) {
                double val = Double.parseDouble(m.group(1));
                String unit = m.group(2);
                int dxa = "px".equalsIgnoreCase(unit) ? (int) Math.round(val * 15.0) : (int) Math.round(val * 20.0);
                p.setIndentationRight(dxa);
            }
        }
        if (styleAttr.contains("text-indent:")) {
            Matcher m = Pattern.compile("text-indent:\\s*(-?[0-9.]+)(pt|px)").matcher(styleAttr);
            if (m.find()) {
                double val = Double.parseDouble(m.group(1));
                String unit = m.group(2);
                int dxa = "px".equalsIgnoreCase(unit) ? (int) Math.round(val * 15.0) : (int) Math.round(val * 20.0);
                if (dxa < 0) {
                    p.setIndentationHanging(Math.abs(dxa));
                } else {
                    p.setIndentationFirstLine(dxa);
                }
            }
        }
    }

    private static class HtmlRunData {
        String text;
        boolean isBreak;
        boolean isTab;
        byte[] imageBytes;
        int imageWidthPx;
        int imageHeightPx;
        InlineStyle style;

        HtmlRunData(String text, InlineStyle style) {
            this.text = text;
            this.style = style;
        }

        HtmlRunData(boolean isBreak) {
            this.isBreak = true;
        }

        HtmlRunData(byte[] imgBytes, int w, int h, InlineStyle style) {
            this.imageBytes = imgBytes;
            this.imageWidthPx = w;
            this.imageHeightPx = h;
            this.style = style;
        }
    }

    private static void collectRunsFromNodes(List<SimpleHtmlNode> nodes, InlineStyle parentStyle, List<HtmlRunData> out, FileStorageService fileStorageService) {
        collectRunsFromNodes(nodes, parentStyle, out, fileStorageService, false);
    }

    private static void collectRunsFromNodes(List<SimpleHtmlNode> nodes, InlineStyle parentStyle, List<HtmlRunData> out, FileStorageService fileStorageService, boolean skipListMarker) {
        if (nodes == null) return;
        for (SimpleHtmlNode node : nodes) {
            if (node.isText()) {
                String text = node.text;
                if (text != null && !text.isEmpty()) {
                    if (text.equals("&nbsp;")) {
                        text = "\u00A0";
                    }
                    out.add(new HtmlRunData(text, parentStyle));
                }
            } else {
                String childTag = node.tag != null ? node.tag.toLowerCase() : "";
                if ("true".equals(node.getAttr("data-docx-tab"))) {
                    HtmlRunData tab = new HtmlRunData("\t", parentStyle);
                    tab.isTab = true;
                    out.add(tab);
                    continue;
                }
                if ("br".equals(childTag)) {
                    out.add(new HtmlRunData(true));
                    continue;
                }
                if ("img".equals(childTag)) {
                    String src = node.getAttr("src");
                    String imageKey = node.getAttr("data-image-key");
                    String lookupSrc = (imageKey != null && !imageKey.isBlank()) ? imageKey : src;
                    if (lookupSrc != null && !lookupSrc.isBlank()) {
                        byte[] bytes = extractImageBytes(lookupSrc, fileStorageService);
                        if ((bytes == null || bytes.length == 0) && src != null && !src.equals(lookupSrc)) {
                            bytes = extractImageBytes(src, fileStorageService);
                        }
                        if (bytes != null && bytes.length > 0) {
                            int w = 194;
                            int h = 124;
                            String styleAttr = node.getAttr("style");
                            Matcher mw = Pattern.compile("width:\\s*([0-9.]+)(px)?").matcher(styleAttr);
                            if (mw.find()) {
                                try { w = (int) Math.round(Double.parseDouble(mw.group(1))); } catch (Exception ignored) {}
                            }
                            Matcher mh = Pattern.compile("height:\\s*([0-9.]+)(px)?").matcher(styleAttr);
                            if (mh.find()) {
                                try { h = (int) Math.round(Double.parseDouble(mh.group(1))); } catch (Exception ignored) {}
                            }
                            out.add(new HtmlRunData(bytes, w, h, parentStyle));
                            continue;
                        }
                    }
                }

                if (skipListMarker && "span".equalsIgnoreCase(childTag) && node.getAttr("class") != null && node.getAttr("class").contains("docx-list-marker")) {
                    continue;
                }
                InlineStyle currentStyle = parentStyle.copy();
                if ("b".equals(childTag) || "strong".equals(childTag) || "th".equals(childTag)) {
                    currentStyle.bold = true;
                }
                if ("i".equals(childTag) || "em".equals(childTag)) {
                    currentStyle.italic = true;
                }
                if ("u".equals(childTag)) {
                    currentStyle.underline = true;
                }
                if ("s".equals(childTag) || "strike".equals(childTag) || "del".equals(childTag)) {
                    currentStyle.strike = true;
                }
                if ("sub".equals(childTag)) {
                    currentStyle.subscript = true;
                }
                if ("sup".equals(childTag)) {
                    currentStyle.superscript = true;
                }
                if ("mark".equals(childTag)) {
                    currentStyle.backgroundColor = "FEF08A";
                }
                parseElementStyle(node, currentStyle);

                collectRunsFromNodes(node.children, currentStyle, out, fileStorageService, skipListMarker);
            }
        }
    }

    private static void appendNodesToParagraph(XWPFParagraph p, List<SimpleHtmlNode> nodes, InlineStyle parentStyle, FileStorageService fileStorageService) {
        List<HtmlRunData> collected = new ArrayList<>();
        boolean paragraphHasNumPr = p.getCTP().isSetPPr() && p.getCTP().getPPr().isSetNumPr();
        collectRunsFromNodes(nodes, parentStyle, collected, fileStorageService, paragraphHasNumPr);
        if (paragraphHasNumPr) {
            for (HtmlRunData rd : collected) {
                if (rd.text != null && !rd.text.trim().isEmpty()) {
                    rd.text = rd.text.replaceFirst("^\\s*\\d+(\\.\\d+)*\\.?\\s+", "");
                    break;
                }
            }
        }

        // HTML indentation is whitespace, whereas Word's intentional spaces use NBSP.
        for (HtmlRunData rd : collected) {
            if (rd.isBreak || rd.imageBytes != null || rd.isTab || (rd.style != null && rd.style.preserveWhitespace)) break;
            if (rd.text != null) {
                rd.text = rd.text.replaceFirst("^[\\t\\r\\n ]+", "");
                if (!rd.text.isEmpty()) break;
            }
        }
        for (int i = collected.size() - 1; i >= 0; i--) {
            HtmlRunData rd = collected.get(i);
            if (rd.isBreak || rd.imageBytes != null || rd.isTab || (rd.style != null && rd.style.preserveWhitespace)) break;
            if (rd.text != null) {
                rd.text = rd.text.replaceFirst("[\\t\\r\\n ]+$", "");
                if (!rd.text.isEmpty()) break;
            }
        }

        if (collected.size() == 1 && collected.get(0).isBreak) return;
        if (collected.stream().allMatch(rd -> !rd.isBreak && rd.imageBytes == null
                && (rd.text == null || rd.text.replace('\u00a0', ' ').isBlank()))) return;

        // 3. Emit runs to paragraph
        for (HtmlRunData rd : collected) {
            if (rd.isBreak) {
                XWPFRun r = p.createRun();
                r.addBreak();
            } else if (rd.imageBytes != null && rd.imageBytes.length > 0) {
                try {
                    byte[] supported = ensureSupportedPictureBytes(rd.imageBytes);
                    int picType = detectPictureType(supported);
                    int wPx = rd.imageWidthPx > 0 ? rd.imageWidthPx : 194;
                    int hPx = rd.imageHeightPx > 0 ? rd.imageHeightPx : 124;
                    XWPFRun imgRun = p.createRun();
                    clearRunHighlight(imgRun);
                    imgRun.addPicture(
                            new java.io.ByteArrayInputStream(supported),
                            picType,
                            "img." + getPictureExtension(picType),
                            org.apache.poi.util.Units.toEMU(wPx),
                            org.apache.poi.util.Units.toEMU(hPx)
                    );
                } catch (Exception e) {
                    log.warn("Failed to embed HTML img in Word paragraph: {}", e.getMessage());
                }
            } else if (rd.text != null && !rd.text.isEmpty()) {
                // Internal tabs or multi-newlines collapse to single space, but preserve non-breaking spaces and intentional spacing
                String t = rd.isTab ? "\t" : rd.text.replace('\t', ' ').replaceAll("[\\r\\n]+", " ");
                if (!t.isEmpty()) {
                    XWPFRun run = p.createRun();
                    if (rd.isTab) run.addTab();
                    else run.setText(t);
                    applyInlineStyle(run, rd.style);
                }
            }
        }
    }

    public static boolean isDecorativeLineNode(SimpleHtmlNode node) {
        if (node == null || node.isText()) return false;
        String tag = node.tag != null ? node.tag.toLowerCase() : "";
        String cls = node.getAttr("class").toLowerCase();
        String vmlAttr = node.getAttr("data-vml-line");
        return "hr".equals(tag) || cls.contains("docx-vml-line") || "true".equalsIgnoreCase(vmlAttr);
    }

    public static List<SimpleHtmlNode> extractDecorativeLines(SimpleHtmlNode node) {
        List<SimpleHtmlNode> list = new ArrayList<>();
        findDecorativeLinesRecursive(node, list);
        return list;
    }

    private static void findDecorativeLinesRecursive(SimpleHtmlNode node, List<SimpleHtmlNode> list) {
        if (node == null || node.isText()) return;
        if (isDecorativeLineNode(node)) {
            list.add(node);
            return;
        }
        for (SimpleHtmlNode child : node.children) {
            findDecorativeLinesRecursive(child, list);
        }
    }

    public static void removeDecorativeLines(SimpleHtmlNode node) {
        if (node == null || node.isText()) return;
        node.children.removeIf(DocxGenerator::isDecorativeLineNode);
        for (SimpleHtmlNode child : node.children) {
            removeDecorativeLines(child);
        }
    }

    public static boolean hasNonWhitespaceText(SimpleHtmlNode node) {
        if (node == null) return false;
        if (node.isText()) {
            return node.text != null && !node.text.replace('\u00a0', ' ').trim().isEmpty();
        }
        if (isDecorativeLineNode(node)) return false;
        for (SimpleHtmlNode child : node.children) {
            if (hasNonWhitespaceText(child)) return true;
        }
        return false;
    }

    public static double getDecorativeLineWidthPt(SimpleHtmlNode node) {
        if (node == null) return 110.0;
        String w = node.getAttr("data-line-width-pt");
        if (w != null && !w.isBlank()) {
            try { return Double.parseDouble(w); } catch (Exception ignored) {}
        }
        for (SimpleHtmlNode child : node.children) {
            if (isDecorativeLineNode(child)) {
                double cw = getDecorativeLineWidthPt(child);
                if (cw > 0) return cw;
            }
        }
        String style = node.getAttr("style");
        if (style != null) {
            Matcher m = Pattern.compile("width:\\s*([0-9.]+)(pt|px)").matcher(style);
            if (m.find()) {
                try {
                    double num = Double.parseDouble(m.group(1));
                    if ("px".equalsIgnoreCase(m.group(2))) num = num * 0.75;
                    if (num > 0) return num;
                } catch (Exception ignored) {}
            }
        }
        return 110.0;
    }

    private static List<SimpleHtmlNode> findBlockElements(SimpleHtmlNode node) {
        List<SimpleHtmlNode> blocks = new ArrayList<>();
        collectBlockElements(node, blocks);
        return blocks;
    }

    private static void collectBlockElements(SimpleHtmlNode node, List<SimpleHtmlNode> blocks) {
        if (node == null || node.isText()) return;
        String tag = node.tag != null ? node.tag.toLowerCase() : "";

        // 1. If this node itself is a decorative line
        if (isDecorativeLineNode(node)) {
            blocks.add(node);
            return;
        }

        // 2. Block elements (p, div, h1-h6)
        if ("p".equals(tag) || "div".equals(tag) || tag.startsWith("h")) {
            List<SimpleHtmlNode> decLines = extractDecorativeLines(node);
            if (!decLines.isEmpty()) {
                // If this block only contains decorative lines (no other meaningful text)
                if (!hasNonWhitespaceText(node)) {
                    blocks.addAll(decLines);
                    return;
                }
                // Has text AND decorative line(s)
                removeDecorativeLines(node);
                blocks.add(node);
                blocks.addAll(decLines);
                return;
            }

            // Check if this block contains nested blocks (e.g. div containing p's or child divs)
            boolean hasChildBlocks = false;
            for (SimpleHtmlNode child : node.children) {
                if (!child.isText() && child.tag != null) {
                    String ct = child.tag.toLowerCase();
                    if ("p".equals(ct) || "div".equals(ct) || ct.startsWith("h") || isDecorativeLineNode(child)) {
                        hasChildBlocks = true;
                        break;
                    }
                }
            }
            if (hasChildBlocks) {
                for (SimpleHtmlNode child : node.children) {
                    collectBlockElements(child, blocks);
                }
                return;
            }

            blocks.add(node);
            return;
        }

        // 3. Any other element (table cell, section, span container, etc.)
        for (SimpleHtmlNode child : node.children) {
            collectBlockElements(child, blocks);
        }
    }

    public static String parseColorToHex(String raw) {
        if (raw == null) return null;
        raw = raw.trim().toLowerCase();
        if (raw.isEmpty() || raw.equals("transparent") || raw.equals("inherit") || raw.equals("initial") || raw.equals("auto")) {
            return null;
        }

        // 1. Hex format: #RRGGBB or #RGB or RRGGBB or RGB
        if (raw.startsWith("#")) {
            raw = raw.substring(1).trim();
        }
        if (raw.matches("^[0-9a-f]{6}$")) {
            return raw.toUpperCase();
        }
        if (raw.matches("^[0-9a-f]{8}$")) { // #RRGGBBAA
            return raw.substring(0, 6).toUpperCase();
        }
        if (raw.matches("^[0-9a-f]{3}$")) {
            return ("" + raw.charAt(0) + raw.charAt(0)
                       + raw.charAt(1) + raw.charAt(1)
                       + raw.charAt(2) + raw.charAt(2)).toUpperCase();
        }

        // 2. rgb(r, g, b) or rgba(r, g, b, a)
        if (raw.startsWith("rgb")) {
            Matcher m = Pattern.compile("rgba?\\s*\\(\\s*(\\d+)\\s*,\\s*(\\d+)\\s*,\\s*(\\d+)").matcher(raw);
            if (m.find()) {
                int r = Math.min(255, Math.max(0, Integer.parseInt(m.group(1))));
                int g = Math.min(255, Math.max(0, Integer.parseInt(m.group(2))));
                int b = Math.min(255, Math.max(0, Integer.parseInt(m.group(3))));
                return String.format("%02X%02X%02X", r, g, b);
            }
        }

        // 3. Named colors common in web/Word
        switch (raw) {
            case "black": return "000000";
            case "white": return "FFFFFF";
            case "red": return "FF0000";
            case "green": return "008000";
            case "blue": return "0000FF";
            case "yellow": return "FFFF00";
            case "orange": return "FFA500";
            case "purple": return "800080";
            case "gray":
            case "grey": return "808080";
            case "lightgray":
            case "lightgrey": return "D3D3D3";
            case "darkgray":
            case "darkgrey": return "A9A9A9";
            case "silver": return "C0C0C0";
            case "maroon": return "800000";
            case "navy": return "000080";
            case "teal": return "008080";
            case "aqua":
            case "cyan": return "00FFFF";
            case "lime": return "00FF00";
            case "fuchsia":
            case "magenta": return "FF00FF";
            case "pink": return "FFC0CB";
            default: return null;
        }
    }

    public static String mapHexToStandardHighlight(String hex) {
        if (hex == null) return null;
        hex = hex.toUpperCase();
        if (hex.equals("FFFF00") || hex.equals("FEF08A") || hex.equals("FFF59D") || hex.equals("FEF9C3")) return "yellow";
        if (hex.equals("00FF00") || hex.equals("BBF7D0") || hex.equals("A7F3D0") || hex.equals("86EFAC") || hex.equals("008000")) return "green";
        if (hex.equals("00FFFF") || hex.equals("BAE6FD") || hex.equals("7DD3FC") || hex.equals("38BDF8") || hex.equals("0000FF")) return "cyan";
        if (hex.equals("FF00FF") || hex.equals("FBCFE8") || hex.equals("F472B6") || hex.equals("EC4899")) return "magenta";
        if (hex.equals("FFA500") || hex.equals("FED7AA") || hex.equals("FDBA74") || hex.equals("FB923C")) return "darkYellow";
        if (hex.equals("E2E8F0") || hex.equals("F1F5F9") || hex.equals("D1D5DB") || hex.equals("E5E7EB") || hex.equals("CCCCCC") || hex.equals("D3D3D3")) return "lightGray";
        if (hex.equals("FF0000") || hex.equals("FCA5A5") || hex.equals("EF4444")) return "red";
        if (hex.equals("808080") || hex.equals("6B7280") || hex.equals("9CA3AF")) return "darkGray";
        return null;
    }

    private static void parseElementStyle(SimpleHtmlNode el, InlineStyle style) {
        if (el == null || style == null) return;

        // 1. Direct tag attributes (e.g. <font face="..." color="..." size="...">)
        String tag = el.tag != null ? el.tag.toLowerCase() : "";
        if ("font".equals(tag)) {
            String face = el.getAttr("face");
            if (!face.isEmpty()) {
                String fam = face.replaceAll("['\"]", "").split(",")[0].trim();
                if (!fam.isEmpty()) style.font = fam;
            }
            String col = el.getAttr("color");
            if (!col.isEmpty()) {
                String hex = parseColorToHex(col);
                if (hex != null) style.color = hex;
            }
            String sz = el.getAttr("size");
            if (!sz.isEmpty()) {
                try {
                    int sizeNum = Integer.parseInt(sz.trim());
                    switch (sizeNum) {
                        case 1: style.fontSize = 10.0; break;
                        case 2: style.fontSize = 11.0; break;
                        case 3: style.fontSize = 12.0; break;
                        case 4: style.fontSize = 14.0; break;
                        case 5: style.fontSize = 18.0; break;
                        case 6: style.fontSize = 24.0; break;
                        case 7: style.fontSize = 36.0; break;
                        default: if (sizeNum > 7) style.fontSize = (double) sizeNum; break;
                    }
                } catch (Exception ignored) {}
            }
        } else if ("mark".equals(tag)) {
            style.backgroundColor = "FEF08A";
        }

        // 2. Parse inline style attribute
        String styleAttr = el.getAttr("style");
        if (styleAttr == null || styleAttr.isEmpty()) return;

        String className = el.getAttr("class").toLowerCase();
        if ("th".equals(tag) || className.contains("font-bold") || className.contains("font-semibold")) {
            style.bold = true;
        }

        String[] parts = styleAttr.split(";");
        for (String part : parts) {
            String[] kv = part.split(":", 2);
            if (kv.length < 2) continue;
            String k = kv[0].trim().toLowerCase();
            String v = kv[1].trim();

            if (k.equals("font-weight") && (v.contains("bold") || v.equals("700") || v.equals("800") || v.equals("900"))) {
                style.bold = true;
            } else if (k.equals("font-style") && v.contains("italic")) {
                style.italic = true;
            } else if (k.equals("text-decoration")) {
                if (v.contains("underline")) style.underline = true;
                if (v.contains("line-through")) style.strike = true;
            } else if (k.equals("color")) {
                String hex = parseColorToHex(v);
                if (hex != null) {
                    style.color = hex;
                }
            } else if (k.equals("background-color") || k.equals("background")) {
                String hex = parseColorToHex(v);
                if (hex != null) {
                    style.backgroundColor = hex;
                }
            } else if (k.equals("white-space")) {
                style.preserveWhitespace = v.equals("pre") || v.equals("pre-wrap") || v.equals("break-spaces");
            } else if (k.equals("vertical-align")) {
                style.superscript = v.equals("super");
                style.subscript = v.equals("sub");
            } else if (k.equals("font-family")) {
                String fam = v.replaceAll("['\"]", "").split(",")[0].trim();
                if (!fam.isEmpty()) {
                    style.font = fam;
                }
            } else if (k.equals("font-size")) {
                Matcher m = Pattern.compile("([0-9.]+)(pt|px)").matcher(v);
                if (m.find()) {
                    double num = Double.parseDouble(m.group(1));
                    if ("px".equalsIgnoreCase(m.group(2))) {
                        num = num * 0.75;
                    }
                    if (num > 0) {
                        style.fontSize = num;
                    }
                }
            }
        }
    }

    private static void applyInlineStyle(XWPFRun run, InlineStyle style) {
        if (run == null || style == null) return;
        run.setBold(style.bold);
        run.setItalic(style.italic);
        if (style.underline) run.setUnderline(UnderlinePatterns.SINGLE);
        if (style.strike) run.setStrikeThrough(true);
        if (style.subscript) run.setSubscript(VerticalAlign.SUBSCRIPT);
        if (style.superscript) run.setSubscript(VerticalAlign.SUPERSCRIPT);
        if (style.color != null && !style.color.isEmpty()) {
            try { run.setColor(style.color); } catch (Exception ignored) {}
        }
        if (style.backgroundColor != null && !style.backgroundColor.isEmpty()) {
            String hl = mapHexToStandardHighlight(style.backgroundColor);
            if (hl == null) hl = "yellow";
            try {
                run.setTextHighlightColor(hl);
            } catch (Exception ignored) {}
        }
        applyRunFont(run, style.font != null && !style.font.isBlank() ? style.font : "Times New Roman",
                style.fontSize != null && style.fontSize > 0 ? style.fontSize : 13.0);
    }

    public static void addVmlLineToRun(XWPFRun r, double wPt) {
        addVmlLineToRun(r, wPt, 480.0);
    }

    public static void addVmlLineToRun(XWPFRun r, double wPt, double containerWidthPt) {
        if (r == null) return;
        if (wPt <= 0) wPt = 110.0;
        double x1 = 0.0;
        if (containerWidthPt > wPt) {
            x1 = Math.round(((containerWidthPt - wPt) / 2.0) * 10.0) / 10.0;
        }
        double x2 = x1 + wPt;
        String vml = "<w:pict xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\" xmlns:v=\"urn:schemas-microsoft-com:vml\">"
            + "<v:line id=\"Line_" + System.nanoTime() + "\" style=\"position:absolute;left:0;text-align:left;z-index:251658240;visibility:visible\" "
            + "from=\"" + String.format(java.util.Locale.US, "%.1f", x1) + "pt,3.6pt\" "
            + "to=\"" + String.format(java.util.Locale.US, "%.1f", x2) + "pt,3.6pt\" "
            + "strokecolor=\"#000000\" strokeweight=\"1pt\" />"
            + "</w:pict>";
        try {
            org.apache.xmlbeans.XmlToken xmlToken = org.apache.xmlbeans.XmlToken.Factory.parse(vml);
            r.getCTR().addNewPict().set(xmlToken);
        } catch (Exception e) {
            r.setText("                            ");
            r.setUnderline(UnderlinePatterns.SINGLE);
        }
    }

    private static void syncHtmlTableToDocx(XWPFDocument doc, SimpleHtmlNode tableEl) {
        syncHtmlTableToDocx(doc, tableEl, null);
    }

    private static void syncHtmlTableToDocx(XWPFDocument doc, SimpleHtmlNode tableEl, FileStorageService fileStorageService) {
        ensureTableSeparation(doc);
        XWPFTable table = doc.createTable();
        table.setWidth("100%");
        table.setTableAlignment(TableRowAlign.CENTER);

        boolean isExplicitlyBorderless = false;
        String tblStyle = tableEl.getAttr("style").toLowerCase();
        String tblClass = tableEl.getAttr("class").toLowerCase();
        String tblDataBorderless = tableEl.getAttr("data-borderless").toLowerCase();
        if (tblStyle.contains("border: none") || tblStyle.contains("border:none")
                || tblStyle.contains("border: 0") || tblClass.contains("borderless")
                || tblClass.contains("docx-table-borderless") || tblClass.contains("no-border")
                || "true".equals(tblDataBorderless)) {
            isExplicitlyBorderless = true;
        }

        if (isExplicitlyBorderless) {
            table.setInsideHBorder(XWPFTable.XWPFBorderType.NONE, 0, 0, "auto");
            table.setInsideVBorder(XWPFTable.XWPFBorderType.NONE, 0, 0, "auto");
            table.setTopBorder(XWPFTable.XWPFBorderType.NONE, 0, 0, "auto");
            table.setBottomBorder(XWPFTable.XWPFBorderType.NONE, 0, 0, "auto");
            table.setLeftBorder(XWPFTable.XWPFBorderType.NONE, 0, 0, "auto");
            table.setRightBorder(XWPFTable.XWPFBorderType.NONE, 0, 0, "auto");
        } else {
            ensureTableFullBorders(table);
        }
        table.setCellMargins(100, 150, 100, 150);

        List<SimpleHtmlNode> trs = tableEl.findByTag("tr");
        if (trs.isEmpty()) return;

        for (int r = 0; r < trs.size(); r++) {
            SimpleHtmlNode tr = trs.get(r);
            XWPFTableRow row = (r == 0) ? table.getRow(0) : table.createRow();
            boolean isHeaderRow = !tr.findByTag("th").isEmpty() || tr.getAttr("class").toLowerCase().contains("header");
            if (isHeaderRow) {
                try { row.setRepeatHeader(true); } catch (Exception ignored) {}
            }
            List<SimpleHtmlNode> cells = new ArrayList<>();
            for (SimpleHtmlNode child : tr.children) {
                if (!child.isText() && ("td".equalsIgnoreCase(child.tag) || "th".equalsIgnoreCase(child.tag))) {
                    cells.add(child);
                }
            }

            // 1. Calculate raw and scaled DXA widths for all cells in this row to match page printable width
            long totalTblW = 9638; // Standard A4 page printable width in DXA (210mm - 2*20mm)
            long[] cellDxaWidths = new long[cells.size()];
            long rowRawTotal = 0;
            for (int ci = 0; ci < cells.size(); ci++) {
                SimpleHtmlNode cNode = cells.get(ci);
                long w = 0;
                String tcWAttr = cNode.getAttr("data-tc-w");
                if (!tcWAttr.isEmpty()) {
                    try { w = Long.parseLong(tcWAttr); } catch (Exception ignored) {}
                }
                if (w <= 0) {
                    String cellStyleAttr = cNode.getAttr("style");
                    Matcher wm = Pattern.compile("width:\\s*([0-9.]+)%").matcher(cellStyleAttr);
                    if (wm.find()) {
                        try {
                            double pct = Double.parseDouble(wm.group(1));
                            w = Math.round(totalTblW * (pct / 100.0));
                        } catch (Exception ignored) {}
                    }
                }
                cellDxaWidths[ci] = w;
                rowRawTotal += w;
            }

            long[] finalDxaWidths = new long[cells.size()];
            long allocatedDxa = 0;
            for (int ci = 0; ci < cells.size(); ci++) {
                if (ci == cells.size() - 1) {
                    finalDxaWidths[ci] = Math.max(500, totalTblW - allocatedDxa);
                } else {
                    long w;
                    if (rowRawTotal > 0 && cellDxaWidths[ci] > 0) {
                        w = Math.round((double) cellDxaWidths[ci] / rowRawTotal * totalTblW);
                    } else {
                        w = totalTblW / Math.max(1, cells.size());
                    }
                    finalDxaWidths[ci] = w;
                    allocatedDxa += w;
                }
            }

            // On the first row, create/update <w:tblGrid>
            if (r == 0 && table.getCTTbl() != null) {
                try {
                    org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblGrid tblGrid =
                            table.getCTTbl().getTblGrid() != null ? table.getCTTbl().getTblGrid() : table.getCTTbl().addNewTblGrid();
                    while (tblGrid.sizeOfGridColArray() > 0) {
                        tblGrid.removeGridCol(0);
                    }
                    for (int ci = 0; ci < cells.size(); ci++) {
                        org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblGridCol col = tblGrid.addNewGridCol();
                        col.setW(java.math.BigInteger.valueOf(finalDxaWidths[ci]));
                    }
                } catch (Exception ignored) {}
            }

            for (int c = 0; c < cells.size(); c++) {
                SimpleHtmlNode cellEl = cells.get(c);
                XWPFTableCell cell;
                if (r == 0 && c == 0) {
                    cell = row.getCell(0);
                } else if (c < row.getTableCells().size()) {
                    cell = row.getCell(c);
                } else {
                    cell = row.createCell();
                }

                boolean isHeaderCell = "th".equalsIgnoreCase(cellEl.tag) || cellEl.getAttr("class").toLowerCase().contains("th");
                cell.setVerticalAlignment(isHeaderCell ? XWPFTableCell.XWPFVertAlign.CENTER : XWPFTableCell.XWPFVertAlign.TOP);

                // Set cell width in DXA (scaled to fit standard printable area)
                long dxaW = finalDxaWidths[c];
                if (dxaW > 0) {
                    try {
                        org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcPr tcPr = cell.getCTTc().isSetTcPr() ? cell.getCTTc().getTcPr() : cell.getCTTc().addNewTcPr();
                        org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblWidth wObj = tcPr.isSetTcW() ? tcPr.getTcW() : tcPr.addNewTcW();
                        wObj.setType(org.openxmlformats.schemas.wordprocessingml.x2006.main.STTblWidth.DXA);
                        wObj.setW(java.math.BigInteger.valueOf(dxaW));
                    } catch (Exception ignored) {}
                }

                applyCellBordersFromHtml(cell, cellEl, isExplicitlyBorderless);

                String cellStyle = cellEl.getAttr("style");
                if (cellStyle.contains("background-color:")) {
                    Matcher m = Pattern.compile("background-color:\\s*#?([0-9a-fA-F]{3,6})").matcher(cellStyle);
                    if (m.find()) {
                        String hex = m.group(1);
                        if (hex.length() == 3) hex = "" + hex.charAt(0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1) + hex.charAt(2) + hex.charAt(2);
                        cell.setColor(hex);
                    }
                }

                List<XWPFParagraph> cParas = cell.getParagraphs();
                List<SimpleHtmlNode> pEls = findBlockElements(cellEl);

                double cWidthPt = dxaW > 0 ? (dxaW / 20.0) : 230.0;

                if (pEls.isEmpty()) {
                    XWPFParagraph cp = cParas.isEmpty() ? cell.addParagraph() : cParas.get(0);
                    while (!cp.getRuns().isEmpty()) cp.removeRun(0);
                    if (isDecorativeLineNode(cellEl)) {
                        cp.setAlignment(ParagraphAlignment.LEFT);
                        cp.setSpacingBefore(0);
                        cp.setSpacingAfter(60);
                        cp.setSpacingBetween(1.0, LineSpacingRule.AUTO);
                        double wPt = getDecorativeLineWidthPt(cellEl);
                        String cellAllText = cellEl.allText().toLowerCase(java.util.Locale.ROOT);
                        if (cellAllText.contains("độc lập") || cellAllText.contains("hạnh phúc")
                                || cellAllText.contains("doc lap") || cellAllText.contains("hanh phuc")) {
                            if (wPt < 130.0 || wPt > 185.0 || Math.abs(wPt - 95.0) < 1.0) {
                                wPt = 156.0;
                            }
                        } else if (cellAllText.contains("tên đơn vị") || cellAllText.contains("ten don vi")
                                || cellAllText.contains("công nghiệp") || cellAllText.contains("cong nghiep")) {
                            if (wPt > 85.0 || wPt < 50.0 || Math.abs(wPt - 95.0) < 1.0) {
                                wPt = 72.0;
                            }
                        }
                        addVmlLineToRun(cp.createRun(), wPt, cWidthPt);
                    } else {
                        applyParagraphFormatting(cp, cellEl);
                        InlineStyle cellDefaultStyle = new InlineStyle();
                        cellDefaultStyle.font = "Times New Roman";
                        cellDefaultStyle.fontSize = 13.0;
                        cellDefaultStyle.bold = isHeaderCell;
                        if (isHeaderCell) {
                            cp.setAlignment(ParagraphAlignment.CENTER);
                        }
                        parseElementStyle(cellEl, cellDefaultStyle);
                        if (cellDefaultStyle.fontSize == null || cellDefaultStyle.fontSize <= 0) {
                            cellDefaultStyle.fontSize = 13.0;
                        }
                        if (cellDefaultStyle.font == null || cellDefaultStyle.font.isBlank()) {
                            cellDefaultStyle.font = "Times New Roman";
                        }
                        appendNodesToParagraph(cp, cellEl.children, cellDefaultStyle, fileStorageService);
                    }
                } else {
                    for (int pi = 0; pi < pEls.size(); pi++) {
                        SimpleHtmlNode pEl = pEls.get(pi);
                        XWPFParagraph cp = (pi == 0 && !cParas.isEmpty()) ? cParas.get(0) : cell.addParagraph();
                        while (!cp.getRuns().isEmpty()) cp.removeRun(0);

                        if (isDecorativeLineNode(pEl)) {
                            cp.setAlignment(ParagraphAlignment.LEFT);
                            cp.setSpacingBefore(0);
                            cp.setSpacingAfter(60);
                            cp.setSpacingBetween(1.0, LineSpacingRule.AUTO);
                            double wPt = getDecorativeLineWidthPt(pEl);

                            // Context-aware calibration:
                            String cellAllText = cellEl.allText().toLowerCase(java.util.Locale.ROOT);
                            if (cellAllText.contains("độc lập") || cellAllText.contains("hạnh phúc")
                                    || cellAllText.contains("doc lap") || cellAllText.contains("hanh phuc")) {
                                if (wPt < 130.0 || wPt > 185.0 || Math.abs(wPt - 95.0) < 1.0) {
                                    wPt = 156.0;
                                }
                            } else if (cellAllText.contains("tên đơn vị") || cellAllText.contains("ten don vi")
                                    || cellAllText.contains("công nghiệp") || cellAllText.contains("cong nghiep")) {
                                if (wPt > 85.0 || wPt < 50.0 || Math.abs(wPt - 95.0) < 1.0) {
                                    wPt = 72.0;
                                }
                            }

                            addVmlLineToRun(cp.createRun(), wPt, cWidthPt);
                        } else {
                            applyParagraphFormatting(cp, pEl);
                            InlineStyle pStyle = new InlineStyle();
                            pStyle.font = "Times New Roman";
                            pStyle.fontSize = 13.0;
                            pStyle.bold = isHeaderCell;
                            if (isHeaderCell) {
                                cp.setAlignment(ParagraphAlignment.CENTER);
                            }
                            parseElementStyle(pEl, pStyle);
                            if (pStyle.fontSize == null || pStyle.fontSize <= 0) {
                                pStyle.fontSize = 13.0;
                            }
                            if (pStyle.font == null || pStyle.font.isBlank()) {
                                pStyle.font = "Times New Roman";
                            }
                            appendNodesToParagraph(cp, pEl.children, pStyle, fileStorageService);
                        }
                    }
                }

            }
        }
    }

    private static void applyCellBordersFromHtml(XWPFTableCell cell, SimpleHtmlNode cellEl, boolean isTableBorderless) {
        try {
            org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcPr tcPr = cell.getCTTc().isSetTcPr() ? cell.getCTTc().getTcPr() : cell.getCTTc().addNewTcPr();
            org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcBorders tcBorders = tcPr.isSetTcBorders() ? tcPr.getTcBorders() : tcPr.addNewTcBorders();

            String style = cellEl.getAttr("style").toLowerCase();
            String className = cellEl.getAttr("class").toLowerCase();

            // Bottom border
            parseAndSetBorderSide(tcBorders.isSetBottom() ? tcBorders.getBottom() : tcBorders.addNewBottom(),
                    "border-bottom", style, className, isTableBorderless);

            // Top border
            parseAndSetBorderSide(tcBorders.isSetTop() ? tcBorders.getTop() : tcBorders.addNewTop(),
                    "border-top", style, className, isTableBorderless);

            // Left border
            parseAndSetBorderSide(tcBorders.isSetLeft() ? tcBorders.getLeft() : tcBorders.addNewLeft(),
                    "border-left", style, className, isTableBorderless);

            // Right border
            parseAndSetBorderSide(tcBorders.isSetRight() ? tcBorders.getRight() : tcBorders.addNewRight(),
                    "border-right", style, className, isTableBorderless);
        } catch (Exception e) {
            log.warn("Failed to apply cell borders from HTML: {}", e.getMessage());
        }
    }

    private static void parseAndSetBorderSide(org.openxmlformats.schemas.wordprocessingml.x2006.main.CTBorder border,
                                              String sideProp, String style, String className, boolean isTableBorderless) {
        String val = extractCssProperty(style, sideProp);
        if (val == null && style.contains("border:")) {
            val = extractCssProperty(style, "border");
        }

        if (val != null) {
            val = val.trim();
            if (val.contains("none") || val.contains("0px") || val.equals("0") || val.contains("hidden")) {
                border.setVal(org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.NONE);
                return;
            }

            // Parse border style: solid, double, dashed, dotted
            org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.Enum bVal = org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.SINGLE;
            if (val.contains("double")) bVal = org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.DOUBLE;
            else if (val.contains("dashed")) bVal = org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.DASHED;
            else if (val.contains("dotted")) bVal = org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.DOTTED;
            border.setVal(bVal);

            // Parse width in pt/px -> 1/8 pt (default sz = 6 for 0.75pt, or 8 for 1pt, or 12 for 1.5pt)
            int sz = 6;
            Matcher mSize = Pattern.compile("([0-9.]+)(pt|px)").matcher(val);
            if (mSize.find()) {
                try {
                    double num = Double.parseDouble(mSize.group(1));
                    String unit = mSize.group(2);
                    if ("pt".equalsIgnoreCase(unit)) {
                        sz = (int) Math.round(num * 8.0);
                    } else { // px
                        sz = (int) Math.round(num * 6.0); // 1px ~ 0.75pt = 6 (1/8 pt)
                    }
                    if (sz < 4) sz = 4;
                    if (sz > 96) sz = 96;
                } catch (Exception ignored) {}
            }
            border.setSz(java.math.BigInteger.valueOf(sz));

            // Parse color
            String color = "000000";
            Matcher mColor = Pattern.compile("#([0-9a-fA-F]{3,6})").matcher(val);
            if (mColor.find()) {
                String hex = mColor.group(1);
                if (hex.length() == 3) {
                    hex = "" + hex.charAt(0) + hex.charAt(0) + hex.charAt(1) + hex.charAt(1) + hex.charAt(2) + hex.charAt(2);
                }
                color = hex;
            }
            border.setColor(color);
            border.setSpace(java.math.BigInteger.ZERO);
            return;
        }

        // If no explicit CSS for this side:
        if (isTableBorderless) {
            border.setVal(org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.NONE);
        } else {
            setSingleBorder(border);
        }
    }

    private static String extractCssProperty(String style, String propName) {
        if (style == null || style.isEmpty()) return null;
        Pattern p = Pattern.compile("(?:^|;)\\s*" + Pattern.quote(propName) + "\\s*:\\s*([^;]+)");
        Matcher m = p.matcher(style);
        if (m.find()) {
            return m.group(1).trim();
        }
        return null;
    }
}
