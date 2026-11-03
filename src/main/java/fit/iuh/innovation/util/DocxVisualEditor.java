package fit.iuh.innovation.util;

import fit.iuh.innovation.dto.request.form.VisualReplacementRequest;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.*;

import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;

@Slf4j
public class DocxVisualEditor {

    public static void applyReplacements(InputStream templateStream, OutputStream out, List<VisualReplacementRequest> requests) throws Exception {
        try (XWPFDocument doc = new XWPFDocument(templateStream)) {
            // Track occurrences globally
            java.util.Map<String, Integer> counts = new java.util.HashMap<>();

            // Process all paragraphs
            processParagraphs(doc.getParagraphs(), doc, requests, counts);

            // Process tables (for text inside tables)
            for (int t = doc.getTables().size() - 1; t >= 0; t--) {
                XWPFTable table = doc.getTables().get(t);
                boolean tableReplaced = false;

                // Check if this table is targeted by a TABLE replacement
                if (!table.getRows().isEmpty()) {
                    XWPFTableRow firstRow = table.getRow(0);
                    String headerText = getRowText(firstRow).trim();
                    for (VisualReplacementRequest req : requests) {
                        if ("TABLE".equals(req.getType()) && headerText.contains(req.getOriginalText().trim())) {
                            // Replace this entire table with a placeholder
                            replaceTableWithPlaceholder(doc, table, req.getFieldKey());
                            tableReplaced = true;
                            break;
                        }
                    }
                }

                if (!tableReplaced) {
                    for (XWPFTableRow row : table.getRows()) {
                        for (XWPFTableCell cell : row.getTableCells()) {
                            processParagraphs(cell.getParagraphs(), null, requests, counts);
                        }
                    }
                }
            }

            // Process headers and footers
            for (XWPFHeader header : doc.getHeaderList()) {
                processParagraphs(header.getParagraphs(), null, requests, counts);
            }
            for (XWPFFooter footer : doc.getFooterList()) {
                processParagraphs(footer.getParagraphs(), null, requests, counts);
            }

            doc.write(out);
        }
    }

    private static void processParagraphs(List<XWPFParagraph> paragraphs, XWPFDocument doc, List<VisualReplacementRequest> requests, java.util.Map<String, Integer> counts) {
        // Iterate FORWARD so that occurrence counting matches frontend linear scanning
        for (int i = 0; i < paragraphs.size(); i++) {
            XWPFParagraph p = paragraphs.get(i);
            String text = p.getText();
            if (text == null || text.isBlank()) continue;

            // Merge runs so we can easily search text
            mergeRuns(p);

            for (XWPFRun run : p.getRuns()) {
                String runText = run.getText(0);
                if (runText == null) continue;

                boolean changed = false;
                for (VisualReplacementRequest req : requests) {
                    if ("TEXT".equals(req.getType()) || "REPEATING".equals(req.getType())) {
                        String target = req.getOriginalText();
                        
                        // We must process occurrences manually to track the index
                        int index = 0;
                        while ((index = runText.indexOf(target, index)) != -1) {
                            int currentCount = counts.getOrDefault(target, 0);
                            
                            // Also check context for robustness
                            boolean matchContext = true;
                            boolean hasContext = false;
                            
                            if (req.getContextBefore() != null && !req.getContextBefore().trim().isEmpty()) {
                                hasContext = true;
                                String safeReq = req.getContextBefore().replaceAll("\\s+", "");
                                String safeActual = runText.substring(0, index).replaceAll("\\s+", "");
                                if (!safeActual.endsWith(safeReq)) matchContext = false;
                            }
                            
                            if (req.getContextAfter() != null && !req.getContextAfter().trim().isEmpty()) {
                                hasContext = true;
                                String safeReq = req.getContextAfter().replaceAll("\\s+", "");
                                String safeActual = runText.substring(index + target.length()).replaceAll("\\s+", "");
                                if (!safeActual.startsWith(safeReq)) matchContext = false;
                            }

                            boolean shouldReplace = false;
                            if (hasContext) {
                                shouldReplace = matchContext;
                            } else {
                                shouldReplace = (req.getOccurrenceIndex() == null || req.getOccurrenceIndex() == currentCount);
                            }

                            if (shouldReplace) {
                                String replacement = Boolean.TRUE.equals(req.getReplaceOriginal()) ?
                                        "[" + req.getFieldKey() + "]" :
                                        target + " [" + req.getFieldKey() + "]";
                                        
                                // Replace only this occurrence
                                runText = runText.substring(0, index) + replacement + runText.substring(index + target.length());
                                changed = true;
                                
                                // Advance index to avoid infinite loop
                                index += replacement.length();
                            } else {
                                // Skip this occurrence
                                index += target.length();
                            }
                            
                            // Increment count since we've passed this occurrence
                            counts.put(target, currentCount + 1);
                        }
                    }
                }

                if (changed) {
                    run.setText(runText, 0);
                }
            }
        }
    }

    private static void replaceTableWithPlaceholder(XWPFDocument doc, XWPFTable table, String fieldKey) {
        int pos = doc.getPosOfTable(table);
        org.apache.xmlbeans.XmlCursor cursor = table.getCTTbl().newCursor();
        XWPFParagraph p = doc.insertNewParagraph(cursor);
        XWPFRun run = p.createRun();
        run.setText("[" + fieldKey + "]");
        run.setBold(true);
        run.setColor("21409A");
        doc.removeBodyElement(pos);
    }

    private static String getRowText(XWPFTableRow row) {
        StringBuilder sb = new StringBuilder();
        for (XWPFTableCell cell : row.getTableCells()) {
            sb.append(cell.getText()).append(" ");
        }
        return sb.toString();
    }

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

        XWPFRun firstRun = runs.get(0);
        firstRun.setText(fullText.toString(), 0);

        for (int i = runs.size() - 1; i > 0; i--) {
            p.removeRun(i);
        }
    }
}
