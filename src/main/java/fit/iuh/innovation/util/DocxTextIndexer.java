package fit.iuh.innovation.util;

import fit.iuh.innovation.entity.TemplateField;
import fit.iuh.innovation.entity.enums.TemplateFieldDataType;
import fit.iuh.shared.exception.InvalidFieldValueException;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.*;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTR;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTRPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTText;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Shared text indexer and run manipulator ensuring 100% fidelity between preview render and generation.
 */
@Slf4j
public class DocxTextIndexer {

    public enum LocationType {
        BODY_PARAGRAPH,
        TABLE_CELL_PARAGRAPH,
        HEADER_PARAGRAPH,
        FOOTER_PARAGRAPH
    }

    public static class IndexedParagraph {
        public final int globalIndex;
        public final LocationType type;
        public final Integer tableIndex;
        public final Integer rowIndex;
        public final Integer cellIndex;
        public final Integer cellParagraphIndex;
        public final int bodyParagraphIndex;
        public final XWPFParagraph paragraph;

        public IndexedParagraph(int globalIndex, LocationType type, Integer tableIndex,
                                Integer rowIndex, Integer cellIndex, Integer cellParagraphIndex,
                                int bodyParagraphIndex, XWPFParagraph paragraph) {
            this.globalIndex = globalIndex;
            this.type = type;
            this.tableIndex = tableIndex;
            this.rowIndex = rowIndex;
            this.cellIndex = cellIndex;
            this.cellParagraphIndex = cellParagraphIndex;
            this.bodyParagraphIndex = bodyParagraphIndex;
            this.paragraph = paragraph;
        }

        public String getText() {
            return paragraph != null ? paragraph.getText() : "";
        }
    }

    /**
     * Traverses doc elements in a deterministic order shared between preview and generation.
     */
    public static List<IndexedParagraph> indexDocument(XWPFDocument doc) {
        List<IndexedParagraph> list = new ArrayList<>();
        if (doc == null) return list;

        int globalCounter = 0;
        int bodyParaCounter = 0;
        int tableCounter = 0;

        for (IBodyElement elem : doc.getBodyElements()) {
            if (elem.getElementType() == BodyElementType.PARAGRAPH) {
                XWPFParagraph p = (XWPFParagraph) elem;
                list.add(new IndexedParagraph(globalCounter++, LocationType.BODY_PARAGRAPH,
                        null, null, null, null, bodyParaCounter++, p));
            } else if (elem.getElementType() == BodyElementType.TABLE) {
                XWPFTable table = (XWPFTable) elem;
                int ti = tableCounter++;
                indexTable(table, ti, list, globalCounter);
            }
        }
        return list;
    }

    private static void indexTable(XWPFTable table, int tableIndex, List<IndexedParagraph> list, int globalCounter) {
        List<XWPFTableRow> rows = table.getRows();
        for (int rIdx = 0; rIdx < rows.size(); rIdx++) {
            XWPFTableRow row = rows.get(rIdx);
            List<XWPFTableCell> cells = row.getTableCells();
            for (int cIdx = 0; cIdx < cells.size(); cIdx++) {
                XWPFTableCell cell = cells.get(cIdx);
                List<XWPFParagraph> paras = cell.getParagraphs();
                for (int cpIdx = 0; cpIdx < paras.size(); cpIdx++) {
                    XWPFParagraph cp = paras.get(cpIdx);
                    list.add(new IndexedParagraph(globalCounter++, LocationType.TABLE_CELL_PARAGRAPH,
                            tableIndex, rIdx, cIdx, cpIdx, -1, cp));
                }
                List<XWPFTable> nested = cell.getTables();
                if (nested != null) {
                    for (int nIdx = 0; nIdx < nested.size(); nIdx++) {
                        indexTable(nested.get(nIdx), tableIndex * 100 + nIdx + 1, list, globalCounter);
                    }
                }
            }
        }
    }

    /**
     * Finds the exact target paragraph for a TemplateField without risking wrong-element replacement.
     */
    public static XWPFParagraph findParagraph(XWPFDocument doc, TemplateField field) {
        if (doc == null || field == null) return null;

        String token1 = "[" + field.getFieldKey() + "]";
        String token2 = "{{" + field.getFieldKey() + "}}";
        String token3 = "${" + field.getFieldKey() + "}";
        String tokenLabel = (field.getLabel() != null && !field.getLabel().isBlank()) ? "[" + field.getLabel().trim() + "]" : null;
        String rawLabel = (field.getLabel() != null && !field.getLabel().isBlank()) ? field.getLabel().trim() : null;

        // 1. Direct Table Cell addressing
        if (field.getTableIndex() != null && field.getTableIndex() >= 0 && field.getTableIndex() < doc.getTables().size()) {
            XWPFTable table = doc.getTables().get(field.getTableIndex());
            int rowIdx = field.getTableRowIndex() != null ? field.getTableRowIndex() : 0;
            if (rowIdx >= 0 && rowIdx < table.getRows().size()) {
                XWPFTableRow row = table.getRow(rowIdx);
                int cellIdx = 0;
                if (field.getTableColumns() != null) {
                    java.util.regex.Matcher m = java.util.regex.Pattern.compile("['\"]cellIndex['\"]\\s*:\\s*(\\d+)").matcher(field.getTableColumns());
                    if (m.find()) {
                        try {
                            cellIdx = Integer.parseInt(m.group(1));
                        } catch (Exception ignored) {}
                    }
                }
                // Check if any cell in row matches token
                for (int ci = 0; ci < row.getTableCells().size(); ci++) {
                    String ct = row.getTableCells().get(ci).getText();
                    if (ct != null && (ct.contains(token1) || ct.contains(token2) || ct.contains(token3) || (tokenLabel != null && ct.contains(tokenLabel)))) {
                        cellIdx = ci;
                        break;
                    }
                }
                if (cellIdx >= 0 && cellIdx < row.getTableCells().size()) {
                    XWPFTableCell cell = row.getCell(cellIdx);
                    if (cell != null && !cell.getParagraphs().isEmpty()) {
                        // First: Search for placeholder token in any paragraph of this cell
                        for (XWPFParagraph cp : cell.getParagraphs()) {
                            String cpt = cp.getText();
                            if (cpt != null && (cpt.contains(token1) || cpt.contains(token2) || cpt.contains(token3) || (tokenLabel != null && cpt.contains(tokenLabel)))) {
                                return cp;
                            }
                        }
                        // Second: Search for label match in any paragraph of this cell (e.g. "KHOA/VIỆN")
                        if (rawLabel != null) {
                            for (XWPFParagraph cp : cell.getParagraphs()) {
                                String cpt = cp.getText();
                                if (cpt != null && cpt.contains(rawLabel)) {
                                    return cp;
                                }
                            }
                        }
                        int pIdx = Math.min(Math.max(0, field.getParagraphIndex()), cell.getParagraphs().size() - 1);
                        return cell.getParagraphs().get(pIdx);
                    }
                }
            }
        }

        // 2. Direct Body Paragraph addressing
        if (field.getParagraphIndex() >= 0 && field.getParagraphIndex() < doc.getParagraphs().size()) {
            XWPFParagraph candidate = doc.getParagraphs().get(field.getParagraphIndex());
            String text = candidate.getText();
            if (text != null && (text.contains(token1) || text.contains(token2) || text.contains(token3) || (tokenLabel != null && text.contains(tokenLabel)))) {
                return candidate;
            }
            if (text == null || text.trim().isEmpty()) {
                return candidate;
            }
        }

        // 3. Fallback: Search all indexed paragraphs for the placeholder token or label token
        for (IndexedParagraph ip : indexDocument(doc)) {
            String txt = ip.getText();
            if (txt != null && (txt.contains(token1) || txt.contains(token2) || txt.contains(token3) || (tokenLabel != null && txt.contains(tokenLabel)))) {
                return ip.paragraph;
            }
        }

        // 3b. Fallback: Search body paragraphs matching raw label or field key (flexible Vietnamese match)
        if (rawLabel != null && !rawLabel.isBlank()) {
            String normLabel = rawLabel.toLowerCase().trim();
            for (int pi = 0; pi < doc.getParagraphs().size(); pi++) {
                XWPFParagraph p = doc.getParagraphs().get(pi);
                String txt = p.getText();
                if (txt != null && txt.toLowerCase().contains(normLabel)) {
                    if (!txt.startsWith("Mẫu ") && !txt.contains("ĐƠN ĐỀ NGHỊ") && !txt.contains("BÁO CÁO MÔ TẢ")) {
                        // If this paragraph is a heading and the next paragraph is empty, return the empty paragraph below!
                        if (pi + 1 < doc.getParagraphs().size()) {
                            XWPFParagraph nextP = doc.getParagraphs().get(pi + 1);
                            if (nextP.getText() == null || nextP.getText().trim().isEmpty() || nextP.getText().contains(token1)) {
                                return nextP;
                            }
                        }
                        return p;
                    }
                }
            }
        }

        // 3c. Specific known Vietnamese administrative/innovation fields fallback
        String k = field.getFieldKey() != null ? field.getFieldKey().toLowerCase() : "";
        for (XWPFParagraph p : doc.getParagraphs()) {
            String txt = p.getText();
            if (txt == null) continue;
            String lower = txt.toLowerCase();
            if (k.contains("chu_dau_tu") && lower.contains("chủ đầu tư")) return p;
            if ((k.contains("linh_vuc") || k.contains("linh_vua")) && (lower.contains("lĩnh vực") || lower.contains("lĩnh vựa"))) return p;
            if (k.contains("bao_mat") && lower.contains("bảo mật")) return p;
            if (k.contains("dieu_kien") && lower.contains("điều kiện")) return p;
            if (k.contains("loi_ich") && lower.contains("lợi ích")) return p;
            if ((k.contains("ten_sang_kien") || k.contains("tac_gia")) && (lower.contains("sáng kiến 2") || (lower.contains("đồng tác giả") && lower.contains(":")))) return p;
        }

        // 4. Default: Return body paragraph if valid index (protecting date/signature paragraphs)
        if (field.getParagraphIndex() >= 0 && field.getParagraphIndex() < doc.getParagraphs().size()) {
            XWPFParagraph p = doc.getParagraphs().get(field.getParagraphIndex());
            String t = p.getText();
            if (t != null && (t.contains("Thành phố Hồ Chí Minh, ngày") || t.contains("Tôi (chúng tôi) xin cam đoan"))) {
                return null;
            }
            return p;
        }

        return null;
    }

    /**
     * Reads the entire text across all <w:t> elements in a run, preventing data loss from getText(0).
     */
    public static String getRunFullText(XWPFRun run) {
        if (run == null) return "";
        CTR ctr = run.getCTR();
        if (ctr == null) return "";
        CTText[] tArray = ctr.getTArray();
        if (tArray == null || tArray.length == 0) {
            String t = run.text();
            return t != null ? t : "";
        }
        if (tArray.length == 1) {
            return tArray[0].getStringValue();
        }
        StringBuilder sb = new StringBuilder();
        for (CTText ct : tArray) {
            if (ct.getStringValue() != null) {
                sb.append(ct.getStringValue());
            }
        }
        return sb.toString();
    }

    /**
     * Strips illegal XML 1.0 control characters that corrupt DOCX files.
     */
    public static String cleanXmlIllegalCharacters(String in) {
        if (in == null) return "";
        return in.replaceAll("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F]", "");
    }

    /**
     * Validates and formats field value per TemplateFieldDataType (vi-VN standards).
     */
    public static String formatFieldValue(String fieldKey, Object value, TemplateFieldDataType dataType) {
        if (value == null) return "";
        String str = cleanXmlIllegalCharacters(value.toString().trim());
        if (str.isEmpty()) return "";

        if (dataType == TemplateFieldDataType.DATE) {
            try {
                if (str.matches("^\\d{4}-\\d{2}-\\d{2}$")) {
                    LocalDate ld = LocalDate.parse(str);
                    return ld.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
                } else {
                    throw new InvalidFieldValueException(fieldKey, value, "Ngày không đúng định dạng yyyy-MM-dd");
                }
            } catch (InvalidFieldValueException ife) {
                throw ife;
            } catch (Exception e) {
                throw new InvalidFieldValueException(fieldKey, value, "Ngày không đúng định dạng yyyy-MM-dd");
            }
        } else if (dataType == TemplateFieldDataType.FILE) {
            String fileName = "Tệp đính kèm";
            if (value instanceof java.util.Map<?, ?> map) {
                if (map.containsKey("fileName")) fileName = String.valueOf(map.get("fileName"));
                else if (map.containsKey("name")) fileName = String.valueOf(map.get("name"));
            } else if (str.startsWith("{") && str.endsWith("}")) {
                try {
                    tools.jackson.databind.JsonNode n = new tools.jackson.databind.ObjectMapper().readTree(str);
                    if (n.has("fileName")) fileName = n.get("fileName").asText();
                    else if (n.has("name")) fileName = n.get("name").asText();
                } catch (Exception ignored) {
                    fileName = str;
                }
            } else {
                fileName = str;
                int slash = str.lastIndexOf('/');
                if (slash >= 0 && slash < str.length() - 1) {
                    fileName = str.substring(slash + 1);
                }
            }
            return "📎 " + fileName + " (Nhấn để mở tệp đính kèm)";
        } else if (dataType == TemplateFieldDataType.NUMBER) {
            try {
                if (str.matches("^-?\\d+(\\.\\d+)?$")) {
                    double d = Double.parseDouble(str);
                    if (d == (long) d) {
                        return NumberFormat.getInstance(Locale.of("vi", "VN")).format((long) d);
                    } else {
                        return NumberFormat.getInstance(Locale.of("vi", "VN")).format(d);
                    }
                } else {
                    throw new InvalidFieldValueException(fieldKey, value, "Số không đúng định dạng số hợp lệ");
                }
            } catch (InvalidFieldValueException ife) {
                throw ife;
            } catch (Exception e) {
                throw new InvalidFieldValueException(fieldKey, value, "Số không đúng định dạng số hợp lệ");
            }
        }
        return str;
    }

    /**
     * Non-destructive token replacement: merges ONLY the runs participating in the token,
     * preserving all other runs, bold/italic, tabs, drawings, and paragraph styles.
     */
    public static boolean replaceTokenInParagraphRuns(XWPFParagraph p, String token, String replacementValue) {
        if (p == null || token == null || token.isEmpty()) return false;
        List<XWPFRun> runs = p.getRuns();
        if (runs.isEmpty()) return false;

        String effectiveReplacement = replacementValue;

        // 1. Check if token is contained entirely within a single run
        for (int ri = 0; ri < runs.size(); ri++) {
            XWPFRun r = runs.get(ri);
            String fullText = getRunFullText(r);
            if (fullText.contains(token)) {
                int idx = fullText.indexOf(token);
                String before = fullText.substring(0, idx);
                String after = fullText.substring(idx + token.length());
                boolean precededByColon = before.endsWith(":");
                if (!precededByColon && idx == 0 && ri > 0) {
                    String prevText = getRunFullText(runs.get(ri - 1));
                    if (prevText != null && prevText.endsWith(":")) {
                        precededByColon = true;
                    }
                }
                if (precededByColon && !effectiveReplacement.startsWith(" ")) {
                    effectiveReplacement = " " + effectiveReplacement;
                }
                setRunTextPreserving(r, before + effectiveReplacement + after);
                return true;
            }
        }

        // 2. Token spans multiple runs: find start and end run indices
        StringBuilder paragraphText = new StringBuilder();
        int[] runStartOffsets = new int[runs.size()];
        int[] runEndOffsets = new int[runs.size()];

        for (int i = 0; i < runs.size(); i++) {
            runStartOffsets[i] = paragraphText.length();
            String rTxt = getRunFullText(runs.get(i));
            paragraphText.append(rTxt);
            runEndOffsets[i] = paragraphText.length();
        }

        String pText = paragraphText.toString();
        int tokenStart = pText.indexOf(token);
        if (tokenStart < 0) return false;
        int tokenEnd = tokenStart + token.length();

        if (tokenStart > 0 && pText.charAt(tokenStart - 1) == ':' && !effectiveReplacement.startsWith(" ")) {
            effectiveReplacement = " " + effectiveReplacement;
        }

        int startRunIdx = -1;
        int endRunIdx = -1;

        for (int i = 0; i < runs.size(); i++) {
            if (tokenStart >= runStartOffsets[i] && tokenStart < runEndOffsets[i]) {
                startRunIdx = i;
            }
            if (tokenEnd > runStartOffsets[i] && tokenEnd <= runEndOffsets[i]) {
                endRunIdx = i;
            }
        }

        if (startRunIdx < 0 || endRunIdx < 0) return false;

        XWPFRun startRun = runs.get(startRunIdx);
        XWPFRun endRun = runs.get(endRunIdx);

        String startRunText = getRunFullText(startRun);
        String endRunText = getRunFullText(endRun);

        int startCut = tokenStart - runStartOffsets[startRunIdx];
        int endCut = tokenEnd - runStartOffsets[endRunIdx];

        String before = startRunText.substring(0, startCut);
        String after = endRunText.substring(endCut);

        // Put replacement into startRun (keeping its exact formatting CTRPr)
        setRunTextPreserving(startRun, before + effectiveReplacement);

        // For runs between startRun and endRun, clear their text
        for (int i = startRunIdx + 1; i < endRunIdx; i++) {
            setRunTextPreserving(runs.get(i), "");
        }

        // Set remaining text into endRun (if different from startRun)
        if (endRunIdx > startRunIdx) {
            setRunTextPreserving(endRun, after);
        }

        return true;
    }

    /**
     * Sets run text while handling newlines (\n -> addBreak) and xml:space="preserve".
     */
    public static void setRunTextPreserving(XWPFRun run, String text) {
        if (run == null) return;
        if (text == null) text = "";

        CTR ctr = run.getCTR();
        // Remove existing text elements
        for (int i = ctr.sizeOfTArray() - 1; i >= 0; i--) {
            ctr.removeT(i);
        }

        if (text.isEmpty()) {
            return;
        }

        boolean hasPreserveSpace = text.startsWith(" ") || text.endsWith(" ") || text.contains("  ");

        String[] lines = text.split("\\r?\\n", -1);
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) {
                run.addBreak();
            }
            if (!lines[i].isEmpty()) {
                CTText ctText = ctr.addNewT();
                ctText.setStringValue(lines[i]);
                if (hasPreserveSpace) {
                    ctText.setSpace(org.apache.xmlbeans.impl.xb.xmlschema.SpaceAttribute.Space.PRESERVE);
                }
            }
        }
    }
}
