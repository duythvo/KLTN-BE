package fit.iuh.service.form.impl;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import fit.iuh.configuration.StorageProperties;
import fit.iuh.dto.request.form.TemplateFieldPositionUpdateRequest;
import fit.iuh.dto.request.form.TemplateFieldSaveRequest;
import fit.iuh.dto.response.form.DocumentGenerateResponse;
import fit.iuh.dto.response.form.TemplateFieldResponse;
import fit.iuh.entity.*;
import fit.iuh.entity.enums.TemplateFieldDataType;
import fit.iuh.exception.AppException;
import fit.iuh.exception.ErrorCode;
import fit.iuh.repository.form.*;
import fit.iuh.service.form.TemplateFieldService;
import fit.iuh.service.storage.FileStorageService;
import fr.opensagres.poi.xwpf.converter.pdf.PdfConverter;
import fr.opensagres.poi.xwpf.converter.pdf.PdfOptions;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.*;
import fit.iuh.util.DocxGenerator;

import org.springframework.core.io.Resource;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class TemplateFieldServiceImpl implements TemplateFieldService {

    FormTemplateRepository formTemplateRepository;
    FormFieldRepository formFieldRepository;
    TemplateVersionRepository templateVersionRepository;
    TemplateFieldRepository templateFieldRepository;
    GeneratedDocumentRepository generatedDocumentRepository;
    FormDataRepository formDataRepository;
    FileStorageService fileStorageService;
    StorageProperties storageProperties;
    ObjectMapper objectMapper;


    // ── Preview HTML ──────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public String renderPreviewHtml(String templateId) {
        TemplateVersion version = getLatestVersion(templateId);

        // Check if there is a saved custom edited HTML for this template version
        String customHtmlKey = version.getFileKey() + ".custom.html";
        try {
            Resource customRes = fileStorageService.loadAsResource(customHtmlKey);
            if (customRes != null && customRes.exists()) {
                try (InputStream cin = customRes.getInputStream()) {
                    String customHtml = new String(cin.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                    if (customHtml != null && !customHtml.isBlank()) {
                        return customHtml;
                    }
                }
            }
        } catch (Exception ignored) {
            // fallback to original docx rendering
        }

        Resource resource = fileStorageService.loadAsResource(version.getFileKey());

        StringBuilder html = new StringBuilder("<div class=\"docx-runs-preview font-['Times_New_Roman',_serif]\" style=\"font-family: 'Times New Roman', serif; font-size: 13pt; line-height: 1.5; color: #111827;\">");
        try (XWPFDocument doc = new XWPFDocument(resource.getInputStream())) {
            List<XWPFParagraph> allParagraphs = doc.getParagraphs();
            List<XWPFTable> allTables = doc.getTables();
            List<IBodyElement> bodyElements = doc.getBodyElements();

            int pCounter = 0;
            for (IBodyElement elem : bodyElements) {
                if (elem.getElementType() == BodyElementType.PARAGRAPH) {
                    XWPFParagraph p = (XWPFParagraph) elem;
                    int pi = pCounter++;

                    // Heading detection (supports English Word, Vietnamese Word, and Word StyleIDs)
                    String style = p.getStyle();
                    String styleId = p.getStyleID();
                    String headingClass = "";
                    String sCombined = ((style != null ? style : "") + " " + (styleId != null ? styleId : "")).toLowerCase();
                    if (sCombined.contains("heading 1") || sCombined.contains("heading1") || sCombined.contains("tiêu đề 1") || sCombined.contains("tieude1") || sCombined.contains("title") || sCombined.contains("tiêu đề")) {
                        headingClass = "docx-heading-1 font-bold text-xl my-3 text-[#1e3a8a]";
                    } else if (sCombined.contains("heading 2") || sCombined.contains("heading2") || sCombined.contains("tiêu đề 2") || sCombined.contains("tieude2") || sCombined.contains("subtitle") || sCombined.contains("phụ đề")) {
                        headingClass = "docx-heading-2 font-bold text-lg my-2 text-[#1e40af]";
                    } else if (sCombined.contains("heading 3") || sCombined.contains("heading3") || sCombined.contains("tiêu đề 3") || sCombined.contains("tieude3")) {
                        headingClass = "docx-heading-3 font-semibold text-base my-1.5 text-[#1e3a8a]";
                    }

                    // Alignment
                    ParagraphAlignment align = p.getAlignment();
                    String textAlign = "left";
                    if (align != null) {
                        switch (align) {
                            case CENTER: textAlign = "center"; break;
                            case RIGHT: textAlign = "right"; break;
                            case BOTH:
                            case DISTRIBUTE: textAlign = "justify"; break;
                            default: textAlign = "left"; break;
                        }
                    }

                    // Spacing & Indentation
                    StringBuilder pStyle = new StringBuilder("text-align: " + textAlign + "; line-height: 1.25; min-height: 1.2em; margin-top: 0;");
                    if (p.getSpacingBefore() > 0) {
                        pStyle.append(" margin-top: ").append(p.getSpacingBefore() / 20.0).append("pt;");
                    }
                    if (p.getSpacingAfter() > 0) {
                        pStyle.append(" margin-bottom: ").append(p.getSpacingAfter() / 20.0).append("pt;");
                    } else {
                        pStyle.append(" margin-bottom: 2px;");
                    }
                    if (p.getIndentationLeft() > 0) {
                        pStyle.append(" margin-left: ").append(p.getIndentationLeft() / 20.0).append("pt;");
                    }
                    if (p.getIndentationRight() > 0) {
                        pStyle.append(" margin-right: ").append(p.getIndentationRight() / 20.0).append("pt;");
                    }
                    if (p.getIndentationFirstLine() > 0) {
                        pStyle.append(" text-indent: ").append(p.getIndentationFirstLine() / 20.0).append("pt;");
                    }

                    html.append("<p class=\"docx-para ").append(headingClass)
                        .append("\" data-p=\"").append(pi)
                        .append("\" style=\"").append(pStyle).append("\">");

                    List<XWPFRun> runs = p.getRuns();
                    if (runs.isEmpty()) {
                        String text = p.getText();
                        if (text != null && !text.isEmpty()) {
                            text = text.replaceFirst("^[\\t\\r\\n ]+", "").replaceFirst("[\\t\\r\\n ]+$", "");
                            html.append("<span data-p=\"").append(pi)
                                .append("\" data-r=\"0\">")
                                .append(escapeHtml(text)).append("</span>");
                        } else {
                            html.append("&nbsp;");
                        }
                    } else {
                        int startRunIdx = 0;
                        while (startRunIdx < runs.size()) {
                            String rText = runs.get(startRunIdx).text();
                            if (rText == null || rText.isEmpty()) rText = runs.get(startRunIdx).toString();
                            if (rText == null) rText = "";
                            if (rText.trim().isEmpty()) {
                                startRunIdx++;
                            } else {
                                break;
                            }
                        }

                        int endRunIdx = runs.size() - 1;
                        while (endRunIdx >= 0) {
                            String rText = runs.get(endRunIdx).text();
                            if (rText == null || rText.isEmpty()) rText = runs.get(endRunIdx).toString();
                            if (rText == null) rText = "";
                            if (rText.trim().isEmpty()) {
                                endRunIdx--;
                            } else {
                                break;
                            }
                        }

                        for (int ri = 0; ri < runs.size(); ri++) {
                            XWPFRun run = runs.get(ri);
                            String text = run.text();
                            if (text == null || text.isEmpty()) text = run.toString();
                            if (text == null) text = "";

                            if (ri < startRunIdx || ri > endRunIdx) {
                                continue;
                            }
                            if (ri == startRunIdx) {
                                text = text.replaceFirst("^[\\t\\r\\n ]+", "");
                            }
                            if (ri == endRunIdx) {
                                text = text.replaceFirst("[\\t\\r\\n ]+$", "");
                            }
                            if (text.isEmpty()) continue;

                            StringBuilder rStyle = new StringBuilder();
                            if (isRunBold(run, p)) rStyle.append("font-weight: bold;");
                            if (isRunItalic(run, p)) rStyle.append("font-style: italic;");
                            if (run.isStrikeThrough()) {
                                rStyle.append("text-decoration: line-through;");
                            } else if (run.getUnderline() != null && run.getUnderline() != UnderlinePatterns.NONE) {
                                rStyle.append("text-decoration: underline;");
                            }
                            if (run.getFontFamily() != null && !run.getFontFamily().isEmpty()) {
                                rStyle.append("font-family: '").append(run.getFontFamily()).append("', 'Times New Roman', serif;");
                            } else {
                                rStyle.append("font-family: 'Times New Roman', serif;");
                            }
                            Double fontSize = run.getFontSizeAsDouble();
                            if (fontSize != null && fontSize > 0) {
                                rStyle.append("font-size: ").append(fontSize).append("pt;");
                            } else if (run.getFontSize() > 0) {
                                rStyle.append("font-size: ").append(run.getFontSize()).append("pt;");
                            } else {
                                rStyle.append("font-size: 13pt;");
                            }
                            String color = run.getColor();
                            if (color != null && !color.isEmpty() && !color.equalsIgnoreCase("auto")) {
                                rStyle.append("color: #").append(color).append(";");
                            }

                            String escaped = escapeHtml(text);
                            html.append("<span data-p=\"").append(pi)
                                .append("\" data-r=\"").append(ri)
                                .append("\" style=\"").append(rStyle).append("\">")
                                .append(escaped.isEmpty() ? "&nbsp;" : escaped)
                                .append("</span>");
                        }
                    }
                    String decLine = extractDecorativeLineHtml(p);
                    if (decLine != null) {
                        html.append(decLine);
                    }
                    html.append("</p>");

                } else if (elem.getElementType() == BodyElementType.TABLE) {
                    XWPFTable table = (XWPFTable) elem;
                    int ti = allTables.indexOf(table);
                    if (ti < 0) continue;

                    boolean hasBorders = false;
                    try {
                        if (table.getCTTbl() != null && table.getCTTbl().getTblPr() != null && table.getCTTbl().getTblPr().getTblBorders() != null) {
                            org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTblBorders b = table.getCTTbl().getTblPr().getTblBorders();
                            if (b.isSetTop() && b.getTop().getVal() != org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.NONE && b.getTop().getVal() != org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.NIL) {
                                hasBorders = true;
                            } else if (b.isSetInsideH() && b.getInsideH().getVal() != org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.NONE && b.getInsideH().getVal() != org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.NIL) {
                                hasBorders = true;
                            }
                        }
                    } catch (Exception ignored) {}

                    String tableBorderCss = hasBorders ? "border: 1px solid #000000;" : "border: none !important;";
                    String cellBorderCss = hasBorders ? "border: 1px solid #000000;" : "border: none !important;";
                    String tableClass = hasBorders ? "docx-table docx-table-bordered" : "docx-table docx-table-borderless";
                    String borderlessAttr = hasBorders ? "data-borderless=\"false\"" : "data-borderless=\"true\"";

                    StringBuilder tStyle = new StringBuilder("border-collapse: collapse; width: 100%; table-layout: fixed; margin: 8px 0; " + tableBorderCss);
                    if (table.getTableAlignment() != null) {
                        switch (table.getTableAlignment()) {
                            case CENTER: tStyle.append(" margin-left: auto; margin-right: auto;"); break;
                            case RIGHT: tStyle.append(" margin-left: auto; margin-right: 0;"); break;
                            default: break;
                        }
                    }

                    html.append("<table class=\"").append(tableClass).append("\" data-t=\"").append(ti)
                        .append("\" ").append(borderlessAttr)
                        .append(" style=\"").append(tStyle).append("\">");

                    List<XWPFTableRow> rows = table.getRows();
                    for (int ri = 0; ri < rows.size(); ri++) {
                        XWPFTableRow row = rows.get(ri);
                        html.append("<tr data-t=\"").append(ti).append("\" data-row=\"").append(ri).append("\">");
                        List<XWPFTableCell> cells = row.getTableCells();

                        long rowTotalW = 0;
                        for (XWPFTableCell c : cells) {
                            try {
                                if (c.getCTTc() != null && c.getCTTc().getTcPr() != null && c.getCTTc().getTcPr().getTcW() != null) {
                                    Object wObj = c.getCTTc().getTcPr().getTcW().getW();
                                    if (wObj != null) {
                                        long bw = (wObj instanceof Number) ? ((Number) wObj).longValue() : Long.parseLong(String.valueOf(wObj));
                                        rowTotalW += bw;
                                    }
                                }
                            } catch (Exception ignored) {}
                        }

                        for (int ci = 0; ci < cells.size(); ci++) {
                            XWPFTableCell cell = cells.get(ci);
                            long cDxa = 0;
                            try {
                                if (cell.getCTTc() != null && cell.getCTTc().getTcPr() != null && cell.getCTTc().getTcPr().getTcW() != null) {
                                    Object wObj = cell.getCTTc().getTcPr().getTcW().getW();
                                    if (wObj != null) {
                                        cDxa = (wObj instanceof Number) ? ((Number) wObj).longValue() : Long.parseLong(String.valueOf(wObj));
                                    }
                                }
                            } catch (Exception ignored) {}
                            double cellPct = (rowTotalW > 0 && cDxa > 0) ? ((double) cDxa / rowTotalW * 100.0) : (100.0 / Math.max(1, cells.size()));
                            StringBuilder cStyle = new StringBuilder(cellBorderCss + " width: " + String.format(java.util.Locale.US, "%.1f", cellPct) + "%; padding: 4px 8px; vertical-align: top;");
                            String cellColor = cell.getColor();
                            if (cellColor != null && !cellColor.isEmpty() && !cellColor.equalsIgnoreCase("auto")) {
                                cStyle.append(" background-color: #").append(cellColor).append(";");
                            }

                            String tcWAttr = (cDxa > 0) ? " data-tc-w=\"" + cDxa + "\"" : "";
                            html.append("<td style=\"").append(cStyle).append("\" data-t=\"").append(ti)
                                .append("\" data-row=\"").append(ri)
                                .append("\" data-cell=\"").append(ci).append("\"").append(tcWAttr).append(">");
                            html.append("<span data-t=\"").append(ti)
                                .append("\" data-row=\"").append(ri)
                                .append("\" data-cell=\"").append(ci).append("\">");

                            List<XWPFParagraph> cParas = cell.getParagraphs();
                            if (cParas.isEmpty()) {
                                String cpText = cell.getText();
                                if (cpText != null) {
                                    cpText = cpText.replaceFirst("^[\\t\\r\\n ]+", "").replaceFirst("[\\t\\r\\n ]+$", "");
                                }
                                html.append(cpText != null && !cpText.isEmpty() ? escapeHtml(cpText) : "&nbsp;");
                            } else {
                                for (int cpi = 0; cpi < cParas.size(); cpi++) {
                                    XWPFParagraph cp = cParas.get(cpi);
                                    ParagraphAlignment cpAlign = cp.getAlignment();
                                    String cpTextAlign = "left";
                                    if (cpAlign != null) {
                                        switch (cpAlign) {
                                            case CENTER: cpTextAlign = "center"; break;
                                            case RIGHT: cpTextAlign = "right"; break;
                                            case BOTH:
                                            case DISTRIBUTE: cpTextAlign = "justify"; break;
                                            default: cpTextAlign = "left"; break;
                                        }
                                    }
                                    if (cp.getCTP() != null && cp.getCTP().getPPr() != null && cp.getCTP().getPPr().getJc() != null) {
                                        org.openxmlformats.schemas.wordprocessingml.x2006.main.STJc.Enum jcVal = cp.getCTP().getPPr().getJc().getVal();
                                        if (jcVal == org.openxmlformats.schemas.wordprocessingml.x2006.main.STJc.CENTER) {
                                            cpTextAlign = "center";
                                        } else if (jcVal == org.openxmlformats.schemas.wordprocessingml.x2006.main.STJc.RIGHT) {
                                            cpTextAlign = "right";
                                        } else if (jcVal == org.openxmlformats.schemas.wordprocessingml.x2006.main.STJc.BOTH) {
                                            cpTextAlign = "justify";
                                        }
                                    }
                                    // For 2-column borderless layout tables (header & signatures), default cell contents to center alignment
                                    if (!hasBorders && cells.size() == 2 && !"right".equals(cpTextAlign) && !"justify".equals(cpTextAlign)) {
                                        cpTextAlign = "center";
                                    }

                                    html.append("<div style=\"text-align: ").append(cpTextAlign).append("; min-height: 1.25em; margin: 2px 0;\">");
                                    List<XWPFRun> cRuns = cp.getRuns();
                                    if (cRuns.isEmpty()) {
                                        String cpText = cp.getText();
                                        if (cpText != null) {
                                            cpText = cpText.replaceFirst("^[\\t\\r\\n ]+", "").replaceFirst("[\\t\\r\\n ]+$", "");
                                        }
                                        if (cpText != null && !cpText.isEmpty()) {
                                            boolean isBold = isRunBold(null, cp);
                                            if (!isBold && !hasBorders && cells.size() == 2 && cpi == 0) {
                                                if (isSignatureCellHeader(cp, cell, row, ci)) isBold = true;
                                            }
                                            StringBuilder sStyle = new StringBuilder("font-family: 'Times New Roman', serif; font-size: 13pt;");
                                            if (isBold) sStyle.append(" font-weight: bold;");
                                            if (isRunItalic(null, cp)) sStyle.append(" font-style: italic;");
                                            html.append("<span style=\"").append(sStyle).append("\">")
                                                .append(escapeHtml(cpText)).append("</span>");
                                        } else {
                                            html.append("&nbsp;");
                                        }
                                    } else {
                                        int cStartIdx = 0;
                                        while (cStartIdx < cRuns.size()) {
                                            String rText = cRuns.get(cStartIdx).text();
                                            if (rText == null || rText.isEmpty()) rText = cRuns.get(cStartIdx).toString();
                                            if (rText == null) rText = "";
                                            if (rText.trim().isEmpty()) cStartIdx++;
                                            else break;
                                        }
                                        int cEndIdx = cRuns.size() - 1;
                                        while (cEndIdx >= 0) {
                                            String rText = cRuns.get(cEndIdx).text();
                                            if (rText == null || rText.isEmpty()) rText = cRuns.get(cEndIdx).toString();
                                            if (rText == null) rText = "";
                                            if (rText.trim().isEmpty()) cEndIdx--;
                                            else break;
                                        }

                                        for (int cri = 0; cri < cRuns.size(); cri++) {
                                            XWPFRun cr = cRuns.get(cri);
                                            String crText = cr.text();
                                            if (crText == null || crText.isEmpty()) crText = cr.toString();
                                            if (crText == null) crText = "";

                                            if (cri < cStartIdx || cri > cEndIdx) continue;
                                            if (cri == cStartIdx) crText = crText.replaceFirst("^[\\t\\r\\n ]+", "");
                                            if (cri == cEndIdx) crText = crText.replaceFirst("[\\t\\r\\n ]+$", "");
                                            if (crText.isEmpty()) continue;

                                            StringBuilder crStyle = new StringBuilder();
                                            boolean isBold = isRunBold(cr, cp);
                                            if (!isBold && !hasBorders && cells.size() == 2 && cpi == 0) {
                                                if (isSignatureCellHeader(cp, cell, row, ci)) {
                                                    isBold = true;
                                                }
                                            }
                                            if (isBold) crStyle.append("font-weight: bold;");
                                            if (isRunItalic(cr, cp)) crStyle.append("font-style: italic;");
                                            if (cr.isStrikeThrough()) crStyle.append("text-decoration: line-through;");
                                            else if (cr.getUnderline() != null && cr.getUnderline() != UnderlinePatterns.NONE) crStyle.append("text-decoration: underline;");
                                            if (cr.getFontFamily() != null && !cr.getFontFamily().isEmpty()) {
                                                crStyle.append("font-family: '").append(cr.getFontFamily()).append("', 'Times New Roman', serif;");
                                            } else {
                                                crStyle.append("font-family: 'Times New Roman', serif;");
                                            }
                                            Double crFs = cr.getFontSizeAsDouble();
                                            if (crFs != null && crFs > 0) crStyle.append("font-size: ").append(crFs).append("pt;");
                                            else if (cr.getFontSize() > 0) crStyle.append("font-size: ").append(cr.getFontSize()).append("pt;");
                                            else crStyle.append("font-size: 12pt;");
                                            String crColor = cr.getColor();
                                            if (crColor != null && !crColor.isEmpty() && !crColor.equalsIgnoreCase("auto")) crStyle.append("color: #").append(crColor).append(";");

                                            html.append("<span style=\"").append(crStyle).append("\">")
                                                .append(escapeHtml(crText))
                                                .append("</span>");
                                        }
                                    }

                                    // Extract and append decorative horizontal line if present
                                    String decLine = extractDecorativeLineHtml(cp);
                                    if (decLine != null) {
                                        html.append(decLine);
                                    }

                                    html.append("</div>");
                                }
                            }
                            html.append("</span></td>");
                        }
                        html.append("</tr>");
                    }
                    html.append("</table>");
                }
            }
        } catch (Exception e) {
            log.error("Failed to render preview HTML for template {}", templateId, e);
            throw new AppException(ErrorCode.TEMPLATE_NOT_FOUND);
        }
        html.append("</div>");
        return html.toString();
    }

    // ── Save Field ────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public TemplateFieldResponse saveField(TemplateFieldSaveRequest req) {
        TemplateVersion version = getLatestVersion(req.getTemplateId());

        if (templateFieldRepository.existsByTemplateVersionIdAndFieldKey(version.getId(), req.getFieldKey())) {
            throw new AppException(ErrorCode.TEMPLATE_FIELD_OVERLAP);
        }

        if (req.getDataType() != TemplateFieldDataType.TABLE && req.getTableIndex() == null) {
            adjustAndValidateTextFieldOffsets(req, version);
        }

        TemplateField field = TemplateField.builder()
                .templateVersion(version)
                .fieldKey(req.getFieldKey())
                .label(req.getLabel())
                .dataType(req.getDataType())
                .paragraphIndex(req.getParagraphIndex() != null ? req.getParagraphIndex() : -1)
                .runIndex(req.getRunIndex() != null ? req.getRunIndex() : -1)
                .startOffset(req.getStartOffset() != null ? req.getStartOffset() : 0)
                .endOffset(req.getEndOffset() != null ? req.getEndOffset() : 0)
                .tableIndex(req.getTableIndex())
                .tableRowIndex(req.getTableRowIndex())
                .tableColumns(req.getTableColumns())
                .build();

        field = templateFieldRepository.save(field);

        // Sync with FormField table so FormTemplate.getFields() includes this field for dynamic forms
        syncFormField(version.getFormTemplate(), req.getFieldKey(), req.getLabel(), req.getDataType(), req.getTableColumns(), req.getParagraphIndex());

        log.info("Saved TemplateField: key={}, version={}", field.getFieldKey(), version.getId());
        return toResponse(field);
    }

    private void syncFormField(FormTemplate template, String fieldKey, String label, TemplateFieldDataType dataType, String tableColumns, Integer paragraphIndex) {
        try {
            FormField formField = formFieldRepository
                    .findByFormTemplateIdAndFieldKey(template.getId(), fieldKey)
                    .orElseGet(() -> FormField.builder()
                            .formTemplate(template)
                            .fieldKey(fieldKey)
                            .build());

            formField.setLabel(label);
            formField.setFieldType(fit.iuh.entity.enums.FieldTypeEnum.valueOf(dataType.name()));
            formField.setTableColumns(tableColumns);
            if (formField.getRequired() == null) {
                formField.setRequired(false);
            }
            if (formField.getOrderIndex() == null || formField.getOrderIndex() == 0) {
                formField.setOrderIndex(paragraphIndex != null && paragraphIndex >= 0 ? paragraphIndex : 0);
            }
            formFieldRepository.save(formField);

        } catch (Exception e) {
            log.warn("Failed to sync FormField for key {}: {}", fieldKey, e.getMessage());
        }
    }


    private void adjustAndValidateTextFieldOffsets(TemplateFieldSaveRequest req, TemplateVersion version) {
        int pIdx = req.getParagraphIndex() != null ? Math.max(0, req.getParagraphIndex()) : 0;
        int rIdx = req.getRunIndex() != null ? Math.max(0, req.getRunIndex()) : 0;
        int startOffset = req.getStartOffset() != null ? Math.max(0, req.getStartOffset()) : 0;
        int endOffset = req.getEndOffset() != null ? req.getEndOffset() : 0;

        Resource resource = fileStorageService.loadAsResource(version.getFileKey());
        try (XWPFDocument doc = new XWPFDocument(resource.getInputStream())) {
            List<XWPFParagraph> paragraphs = doc.getParagraphs();
            if (paragraphs.isEmpty()) {
                req.setParagraphIndex(0);
                req.setRunIndex(0);
                req.setStartOffset(0);
                req.setEndOffset(1);
                return;
            }
            if (pIdx >= paragraphs.size()) {
                pIdx = paragraphs.size() - 1;
            }
            req.setParagraphIndex(pIdx);

            XWPFParagraph paragraph = paragraphs.get(pIdx);
            List<XWPFRun> runs = paragraph.getRuns();
            if (runs.isEmpty()) {
                String pText = paragraph.getText();
                int pLen = pText == null ? 0 : pText.length();
                req.setRunIndex(0);
                req.setStartOffset(0);
                req.setEndOffset(Math.max(1, pLen));
                return;
            }
            if (rIdx >= runs.size()) {
                rIdx = runs.size() - 1;
            }
            req.setRunIndex(rIdx);

            XWPFRun run = runs.get(rIdx);
            String text = run.text();
            if (text == null || text.isEmpty()) text = run.toString();
            int len = text == null ? 0 : text.length();

            if (len == 0) {
                req.setStartOffset(0);
                req.setEndOffset(1);
            } else {
                if (startOffset >= len) startOffset = 0;
                if (endOffset <= startOffset || endOffset > len) endOffset = len;

                req.setStartOffset(startOffset);
                req.setEndOffset(endOffset);
            }
        } catch (AppException ae) {
            throw ae;
        } catch (Exception e) {
            log.warn("Could not inspect docx run length, using fallback offsets: {}", e.getMessage());
        }
    }


    // ── Get Fields ────────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public List<TemplateFieldResponse> getFields(String templateId) {
        TemplateVersion version = getLatestVersion(templateId);
        return templateFieldRepository
                .findByTemplateVersionIdOrderByParagraphIndexAscRunIndexAscStartOffsetAsc(version.getId())
                .stream().map(this::toResponse).collect(Collectors.toList());
    }

    // ── Delete Field ──────────────────────────────────────────────────────────

    @Override
    @Transactional
    public void deleteField(String fieldId) {
        TemplateField field = templateFieldRepository.findById(fieldId)
                .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_FIELD_NOT_FOUND));

        String templateId = field.getTemplateVersion().getFormTemplate().getId();
        String key = field.getFieldKey();

        templateFieldRepository.delete(field);

        formFieldRepository.findByFormTemplateIdAndFieldKey(templateId, key)
                .ifPresent(formFieldRepository::delete);
    }

    @Override
    @Transactional
    public void clearAllFields(String templateId) {
        FormTemplate template = formTemplateRepository.findById(templateId)
                .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_NOT_FOUND));

        // 1. Clean up generated documents referencing this template and delete physical files
        List<GeneratedDocument> genDocs = generatedDocumentRepository.findByFormTemplateId(template.getId());
        for (GeneratedDocument gd : genDocs) {
            if (gd.getDocxFilePath() != null) {
                try {
                    fileStorageService.delete(gd.getDocxFilePath());
                } catch (Exception ignored) {}
            }
            if (gd.getPdfFilePath() != null) {
                try {
                    fileStorageService.delete(gd.getPdfFilePath());
                } catch (Exception ignored) {}
            }
        }
        generatedDocumentRepository.deleteAll(genDocs);

        // 2. Clean up form data referencing this template
        List<FormData> formDataList = formDataRepository.findByFormTemplateId(template.getId());
        formDataRepository.deleteAll(formDataList);

        // 3. Clean up versions, fields and associated files
        List<TemplateVersion> versions = templateVersionRepository
                .findByFormTemplateIdOrderByVersionNumberDesc(template.getId());
        for (TemplateVersion v : versions) {
            templateFieldRepository.deleteByTemplateVersionId(v.getId());
            if (v.getFileKey() != null) {
                try {
                    fileStorageService.delete(v.getFileKey());
                } catch (Exception ignored) {}
                try {
                    fileStorageService.delete(v.getFileKey() + ".custom.html");
                } catch (Exception ignored) {}
            }
        }
        templateVersionRepository.deleteAll(versions);
        formFieldRepository.deleteByFormTemplateId(template.getId());

        // 4. Delete stored file
        if (template.getTemplateFilePath() != null) {
            try {
                fileStorageService.delete(template.getTemplateFilePath());
            } catch (Exception ignored) {}
        }

        if (template.getInnovationRound() != null && template.getInnovationRound().getFormTemplates() != null) {
            template.getInnovationRound().getFormTemplates().remove(template);
        }

        // 5. Delete template entity cleanly
        formTemplateRepository.delete(template);
        log.info("Cleared configuration, deleted generated docs, files and removed template {}", templateId);
    }

    @Override
    @Transactional
    public void saveWordContent(String templateId, String htmlContent) {
        TemplateVersion version = getLatestVersion(templateId);
        if (htmlContent == null || htmlContent.isBlank()) return;

        // 1. Store custom HTML to MinIO
        String customHtmlKey = version.getFileKey() + ".custom.html";
        try (InputStream in = new ByteArrayInputStream(htmlContent.getBytes(java.nio.charset.StandardCharsets.UTF_8))) {
            fileStorageService.store(in, "", customHtmlKey);
            log.info("Saved custom Word HTML for template {} at {}", templateId, customHtmlKey);
        } catch (Exception e) {
            log.error("Failed to store custom Word HTML for template {}", templateId, e);
            throw new AppException(ErrorCode.MINIO_UPLOAD_FAILED);
        }

        // 2. Synchronize all Word HTML edits (deletions, text modifications, formatting, tables) into the underlying .docx file in MinIO
        try {
            Resource resource = fileStorageService.loadAsResource(version.getFileKey());
            try (XWPFDocument doc = new XWPFDocument(resource.getInputStream())) {
                DocxGenerator.syncHtmlToDocx(doc, htmlContent);

                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                doc.write(baos);
                byte[] updatedDocxBytes = baos.toByteArray();
                fileStorageService.store(new ByteArrayInputStream(updatedDocxBytes), "", version.getFileKey());

                FormTemplate formTemplate = version.getFormTemplate();
                formTemplate.setTemplateFilePath(version.getFileKey());
                formTemplateRepository.save(formTemplate);

                log.info("Successfully updated underlying docx with all Word edits for template {}", templateId);
            }
        } catch (Throwable e) {
            log.error("Could not sync HTML edits into docx for template {}: {}", templateId, e.getMessage(), e);
        }
    }

    @Override
    @Transactional
    public TemplateFieldResponse updateField(String fieldId, TemplateFieldSaveRequest req) {
        TemplateField field = templateFieldRepository.findById(fieldId)
                .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_FIELD_NOT_FOUND));

        TemplateVersion version = field.getTemplateVersion();
        String oldKey = field.getFieldKey();
        String newKey = req.getFieldKey();

        // If key changed, check if newKey already exists on another field in the same version
        if (!oldKey.equals(newKey) && templateFieldRepository.existsByTemplateVersionIdAndFieldKey(version.getId(), newKey)) {
            throw new AppException(ErrorCode.TEMPLATE_FIELD_OVERLAP);
        }

        field.setFieldKey(newKey);
        field.setLabel(req.getLabel());
        if (req.getDataType() != null) {
            field.setDataType(req.getDataType());
        }
        if (req.getTableColumns() != null) {
            field.setTableColumns(req.getTableColumns());
        }
        if (req.getTableIndex() != null) {
            field.setTableIndex(req.getTableIndex());
        }
        if (req.getTableRowIndex() != null) {
            field.setTableRowIndex(req.getTableRowIndex());
        }

        field = templateFieldRepository.save(field);

        // Sync with FormField table
        if (!oldKey.equals(newKey)) {
            formFieldRepository.findByFormTemplateIdAndFieldKey(version.getFormTemplate().getId(), oldKey)
                    .ifPresent(formFieldRepository::delete);
        }
        syncFormField(version.getFormTemplate(), field.getFieldKey(), field.getLabel(), field.getDataType(), field.getTableColumns(), field.getParagraphIndex());

        log.info("Updated TemplateField {}: newKey={}, label={}, dataType={}", fieldId, newKey, field.getLabel(), field.getDataType());
        return toResponse(field);
    }

    @Override
    @Transactional
    public TemplateFieldResponse updateFieldPosition(String fieldId, TemplateFieldPositionUpdateRequest req) {
        TemplateField field = templateFieldRepository.findById(fieldId)
                .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_FIELD_NOT_FOUND));

        if (req.getParagraphIndex() != null) field.setParagraphIndex(req.getParagraphIndex());
        if (req.getRunIndex() != null) field.setRunIndex(req.getRunIndex());
        if (req.getStartOffset() != null) field.setStartOffset(req.getStartOffset());
        if (req.getEndOffset() != null) field.setEndOffset(req.getEndOffset());
        if (req.getTableIndex() != null) field.setTableIndex(req.getTableIndex());
        if (req.getTableRowIndex() != null) field.setTableRowIndex(req.getTableRowIndex());

        field = templateFieldRepository.save(field);
        log.info("Updated position for field {}: p={}, r={}, t={}, row={}",
                field.getFieldKey(), field.getParagraphIndex(), field.getRunIndex(), field.getTableIndex(), field.getTableRowIndex());
        return toResponse(field);
    }

    // ── Generate Document V2 ──────────────────────────────────────────────────


    @Override
    @Transactional
    public DocumentGenerateResponse generateDocumentV2(String templateId, Map<String, Object> data) {
        TemplateVersion version = getLatestVersion(templateId);
        FormTemplate template = version.getFormTemplate();

        List<TemplateField> allFields = templateFieldRepository
                .findByTemplateVersionIdOrderByParagraphIndexAscRunIndexAscStartOffsetAsc(version.getId());

        Resource resource = fileStorageService.loadAsResource(version.getFileKey());
        try (XWPFDocument doc = new XWPFDocument(resource.getInputStream())) {

            DocxGenerator.applyFieldsToDoc(doc, allFields, data, fileStorageService);

            // Write docx
            ByteArrayOutputStream docxOut = new ByteArrayOutputStream();
            doc.write(docxOut);
            byte[] docxBytes = docxOut.toByteArray();


            // Upload docx to MinIO
            String docId = UUID.randomUUID().toString();
            String subDir = storageProperties.getGeneratedDir() + "/" + docId;
            String docxKey = fileStorageService.store(
                    new ByteArrayInputStream(docxBytes), subDir, "output.docx");

            // Persist record
            GeneratedDocument genDoc = GeneratedDocument.builder()
                    .formTemplate(template)
                    .generatedBy(getCurrentUserId())
                    .docxFilePath(docxKey)
                    .generatedFileName("output_" + docId + ".docx")
                    .originalTemplateName(template.getOriginalFileName())
                    .fileSize((long) docxBytes.length)
                    .build();
            final GeneratedDocument savedDoc = generatedDocumentRepository.save(genDoc);

            // Convert and upload PDF asynchronously in background to make DOCX generation & download INSTANT (100ms vs 8s)
            java.util.concurrent.CompletableFuture.runAsync(() -> {
                try (XWPFDocument docForPdf = new XWPFDocument(new ByteArrayInputStream(docxBytes));
                     ByteArrayOutputStream pdfOut = new ByteArrayOutputStream()) {
                    PdfConverter.getInstance().convert(docForPdf, pdfOut, PdfOptions.create());
                    String asyncPdfKey = fileStorageService.store(
                            new ByteArrayInputStream(pdfOut.toByteArray()), subDir, "output.pdf");
                    generatedDocumentRepository.findById(savedDoc.getId()).ifPresent(d -> {
                        d.setPdfFilePath(asyncPdfKey);
                        generatedDocumentRepository.save(d);
                    });
                    log.info("Background PDF conversion completed for {}", docId);
                } catch (Exception e) {
                    log.warn("Background PDF conversion skipped/failed for {}: {}", docId, e.getMessage());
                }
            });

            // Presigned URLs (15-minute validity)
            String docxUrl = fileStorageService.getPresignedUrl(docxKey, 15);

            return DocumentGenerateResponse.builder()
                    .generatedDocumentId(savedDoc.getId())
                    .docxPresignedUrl(docxUrl)
                    .pdfPresignedUrl(null)
                    .build();

        } catch (AppException ae) {
            throw ae;
        } catch (Exception e) {
            log.error("generateDocumentV2 failed for template {}", templateId, e);
            throw new AppException(ErrorCode.DOCUMENT_GENERATION_FAILED);
        }
    }



    // ── Helpers ───────────────────────────────────────────────────────────────

    private TemplateVersion getLatestVersion(String templateId) {
        if (!formTemplateRepository.existsById(templateId)) {
            throw new AppException(ErrorCode.TEMPLATE_NOT_FOUND);
        }
        return templateVersionRepository
                .findTopByFormTemplateIdOrderByVersionNumberDesc(templateId)
                .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_VERSION_NOT_FOUND));
    }

    private TemplateFieldResponse toResponse(TemplateField f) {
        return TemplateFieldResponse.builder()
                .id(f.getId())
                .fieldKey(f.getFieldKey())
                .label(f.getLabel())
                .dataType(f.getDataType())
                .paragraphIndex(f.getParagraphIndex())
                .runIndex(f.getRunIndex())
                .startOffset(f.getStartOffset())
                .endOffset(f.getEndOffset())
                .tableIndex(f.getTableIndex())
                .tableRowIndex(f.getTableRowIndex())
                .tableColumns(f.getTableColumns())
                .build();
    }

    private String extractDecorativeLineHtml(XWPFParagraph p) {
        if (p == null) return null;
        boolean hasLine = false;
        double lineWidthPt = 0;

        for (XWPFRun r : p.getRuns()) {
            if (r.getCTR() != null) {
                String xml = r.getCTR().xmlText();
                if (xml.contains("<v:line") || xml.contains(":pict") || xml.contains(":drawing")) {
                    hasLine = true;
                    java.util.regex.Matcher lm = java.util.regex.Pattern.compile("from=\"([0-9.]+)pt[^\"]*\"\\s+to=\"([0-9.]+)pt[^\"]*\"").matcher(xml);
                    if (lm.find()) {
                        try {
                            double x1 = Double.parseDouble(lm.group(1));
                            double x2 = Double.parseDouble(lm.group(2));
                            lineWidthPt = Math.abs(x2 - x1);
                        } catch (Exception ignored) {}
                    }
                    break;
                }
            }
        }

        if (!hasLine && p.getCTP() != null) {
            String pXml = p.getCTP().xmlText();
            if (pXml.contains("<v:line")) {
                hasLine = true;
                java.util.regex.Matcher lm = java.util.regex.Pattern.compile("from=\"([0-9.]+)pt[^\"]*\"\\s+to=\"([0-9.]+)pt[^\"]*\"").matcher(pXml);
                if (lm.find()) {
                    try {
                        double x1 = Double.parseDouble(lm.group(1));
                        double x2 = Double.parseDouble(lm.group(2));
                        lineWidthPt = Math.abs(x2 - x1);
                    } catch (Exception ignored) {}
                }
            }
        }

        if (!hasLine) return null;

        int widthPx = 130;
        if (lineWidthPt > 0) {
            widthPx = (int) Math.round(lineWidthPt * 1.33);
            if (widthPx < 40) widthPx = 80;
            if (widthPx > 300) widthPx = 250;
        }
        return "<div class=\"docx-vml-line\" data-vml-line=\"true\" data-line-width-pt=\"" + (lineWidthPt > 0 ? lineWidthPt : 95)
                + "\" style=\"border-bottom: 1.5px solid #000000; width: " + widthPx + "px; max-width: 70%; margin: 3px auto 4px auto; height: 1px;\"></div>";
    }

    private boolean checkXmlForTag(String xml, String tagName) {
        if (xml == null || xml.isEmpty()) return false;
        java.util.regex.Pattern p = java.util.regex.Pattern.compile("<(?:\\w+:)?(" + tagName + "|" + tagName + "Cs)(?:/|\\s|>)", java.util.regex.Pattern.CASE_INSENSITIVE);
        java.util.regex.Matcher m = p.matcher(xml);
        while (m.find()) {
            int start = m.start();
            int end = xml.indexOf('>', start);
            if (end > start) {
                String tagContent = xml.substring(start, end + 1).toLowerCase();
                if (!tagContent.contains("val=\"0\"") && !tagContent.contains("val=\"false\"") && !tagContent.contains("val=\"off\"")) {
                    return true;
                }
            } else {
                return true;
            }
        }
        return false;
    }

    private boolean isSignatureCellHeader(XWPFParagraph cp, XWPFTableCell cell, XWPFTableRow row, int ci) {
        if (cp == null) return false;
        String text = cp.getText();
        if (text == null || text.isBlank()) return false;
        String clean = text.trim();
        String upper = clean.toUpperCase(java.util.Locale.ROOT);
        if (upper.contains("NGƯỜI BÁO CÁO") || upper.contains("TRƯỞNG ĐƠN VỊ") || upper.contains("THỦ TRƯỞNG")
                || upper.contains("HIỆU TRƯỞNG") || upper.contains("CHỦ TỊCH") || upper.contains("NGƯỜI KHAI")
                || upper.contains("XÁC NHẬN") || upper.contains("TRƯỞNG KHOA") || upper.contains("TRƯỞNG PHÒNG")
                || upper.contains("GIÁM ĐỐC")) {
            return true;
        }
        int otherCi = (ci == 0) ? 1 : 0;
        if (row != null && otherCi < row.getTableCells().size()) {
            XWPFTableCell otherCell = row.getCell(otherCi);
            if (otherCell != null && !otherCell.getParagraphs().isEmpty()) {
                XWPFParagraph otherP = otherCell.getParagraphs().get(0);
                for (XWPFRun r : otherP.getRuns()) {
                    if (isRunBold(r, otherP)) {
                        if (clean.length() >= 3 && clean.equals(clean.toUpperCase(java.util.Locale.ROOT))) {
                            return true;
                        }
                        break;
                    }
                }
            }
        }
        return false;
    }

    private boolean isRunBold(XWPFRun run, XWPFParagraph para) {
        if (run != null) {
            if (run.isBold()) return true;
            try {
                if (run.getCTR() != null) {
                    String runXml = run.getCTR().xmlText();
                    if (checkXmlForTag(runXml, "b")) return true;
                    // Check character style referenced in run
                    if (runXml.contains("rStyle") && para != null && para.getDocument() != null && para.getDocument().getStyles() != null) {
                        java.util.regex.Matcher m = java.util.regex.Pattern.compile("rStyle[^>]*val=\"([^\"]+)\"").matcher(runXml);
                        if (m.find()) {
                            XWPFStyle s = para.getDocument().getStyles().getStyle(m.group(1));
                            if (s != null && s.getCTStyle() != null && checkXmlForTag(s.getCTStyle().xmlText(), "b")) {
                                return true;
                            }
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
        if (para != null) {
            try {
                if (para.getCTP() != null) {
                    if (para.getCTP().getPPr() != null) {
                        String pprXml = para.getCTP().getPPr().xmlText();
                        if (checkXmlForTag(pprXml, "b")) return true;
                        if (pprXml.contains("pStyle") && para.getDocument() != null && para.getDocument().getStyles() != null) {
                            java.util.regex.Matcher m = java.util.regex.Pattern.compile("pStyle[^>]*val=\"([^\"]+)\"").matcher(pprXml);
                            if (m.find()) {
                                XWPFStyle s = para.getDocument().getStyles().getStyle(m.group(1));
                                if (s != null && s.getCTStyle() != null && checkXmlForTag(s.getCTStyle().xmlText(), "b")) {
                                    return true;
                                }
                            }
                        }
                    }
                    if (checkXmlForTag(para.getCTP().xmlText(), "b")) return true;
                }
            } catch (Exception ignored) {}
            if (para.getStyle() != null) {
                String s = para.getStyle().toLowerCase();
                if (s.contains("heading") || s.contains("title") || s.contains("bold") || s.contains("tieude")) {
                    return true;
                }
                if (para.getDocument() != null && para.getDocument().getStyles() != null) {
                    try {
                        XWPFStyle style = para.getDocument().getStyles().getStyle(para.getStyle());
                        if (style != null && style.getCTStyle() != null && checkXmlForTag(style.getCTStyle().xmlText(), "b")) {
                            return true;
                        }
                    } catch (Exception ignored) {}
                }
            }
        }
        return false;
    }

    private boolean isRunItalic(XWPFRun run, XWPFParagraph para) {
        if (run != null) {
            if (run.isItalic()) return true;
            try {
                if (run.getCTR() != null) {
                    String runXml = run.getCTR().xmlText();
                    if (checkXmlForTag(runXml, "i")) return true;
                    if (runXml.contains("rStyle") && para != null && para.getDocument() != null && para.getDocument().getStyles() != null) {
                        java.util.regex.Matcher m = java.util.regex.Pattern.compile("rStyle[^>]*val=\"([^\"]+)\"").matcher(runXml);
                        if (m.find()) {
                            XWPFStyle s = para.getDocument().getStyles().getStyle(m.group(1));
                            if (s != null && s.getCTStyle() != null && checkXmlForTag(s.getCTStyle().xmlText(), "i")) {
                                return true;
                            }
                        }
                    }
                }
            } catch (Exception ignored) {}
        }
        if (para != null) {
            try {
                if (para.getCTP() != null) {
                    if (para.getCTP().getPPr() != null) {
                        String pprXml = para.getCTP().getPPr().xmlText();
                        if (checkXmlForTag(pprXml, "i")) return true;
                    }
                    if (checkXmlForTag(para.getCTP().xmlText(), "i")) return true;
                }
            } catch (Exception ignored) {}
        }
        return false;
    }

    private String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private String getCurrentUserId() {
        try {
            return SecurityContextHolder.getContext().getAuthentication().getName();
        } catch (Exception e) {
            return null;
        }
    }
}
