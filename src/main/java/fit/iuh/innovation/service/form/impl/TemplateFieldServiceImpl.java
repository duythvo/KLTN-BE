package fit.iuh.innovation.service.form.impl;
import fit.iuh.innovation.entity.enums.FieldTypeEnum;
import fit.iuh.shared.entity.User;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.innovation.dto.request.form.TemplateFieldPositionUpdateRequest;
import fit.iuh.innovation.dto.request.form.TemplateFieldSaveRequest;
import fit.iuh.innovation.dto.response.form.DocumentGenerateResponse;
import fit.iuh.innovation.dto.response.form.TemplateFieldResponse;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.TemplateFieldDataType;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.innovation.repository.form.*;
import fit.iuh.innovation.service.form.TemplateFieldService;
import fit.iuh.shared.service.storage.FileStorageService;
import fr.opensagres.poi.xwpf.converter.pdf.PdfConverter;
import fr.opensagres.poi.xwpf.converter.pdf.PdfOptions;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.xwpf.usermodel.*;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.*;
import fit.iuh.innovation.util.DocxGenerator;

import org.springframework.core.io.Resource;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.math.BigInteger;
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
                        return sanitizeWordHtml(customHtml);
                    }
                }
            }
        } catch (Exception ignored) {
            // fallback to original docx rendering
        }

        Resource resource = fileStorageService.loadAsResource(version.getFileKey());

        StringBuilder html = new StringBuilder("<div class=\"docx-runs-preview font-['Times_New_Roman',_serif]\" style=\"font-family: 'Times New Roman', serif; font-size: 13pt; line-height: 1.25; color: #111827;\">");
        try (XWPFDocument doc = new XWPFDocument(resource.getInputStream())) {
            if (doc.getDocument().getBody().isSetSectPr()) {
                CTSectPr section = doc.getDocument().getBody().getSectPr();
                String[] names = {"width", "height", "top", "right", "bottom", "left"};
                Object[] values = {
                    section.isSetPgSz() ? section.getPgSz().getW() : null,
                    section.isSetPgSz() ? section.getPgSz().getH() : null,
                    section.isSetPgMar() ? section.getPgMar().getTop() : null,
                    section.isSetPgMar() ? section.getPgMar().getRight() : null,
                    section.isSetPgMar() ? section.getPgMar().getBottom() : null,
                    section.isSetPgMar() ? section.getPgMar().getLeft() : null
                };
                StringBuilder layout = new StringBuilder("<div data-docx-layout=\"true\" style=\"display:none\"")
                        .append(" data-page-count=\"").append(Math.max(1, doc.getProperties().getExtendedProperties().getPages())).append("\"");
                for (int i = 0; i < names.length; i++) {
                    if (values[i] != null) layout.append(" data-page-").append(names[i]).append("=\"")
                            .append(Double.parseDouble(values[i].toString()) / 15.0).append("\"");
                }
                html.append(layout).append("></div>");
            }

            List<XWPFParagraph> allParagraphs = doc.getParagraphs();
            List<XWPFTable> allTables = doc.getTables();
            List<IBodyElement> bodyElements = doc.getBodyElements();
            Map<BigInteger, int[]> numCounters = new HashMap<>();

            double currentCumHeightPt = 0.0;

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
                    String tbAlign = extractTextBoxAlignment(p);
                    if (tbAlign != null) {
                        textAlign = tbAlign;
                        if ("right".equals(tbAlign)) {
                            p.setAlignment(ParagraphAlignment.RIGHT);
                        } else if ("center".equals(tbAlign)) {
                            p.setAlignment(ParagraphAlignment.CENTER);
                        } else if ("left".equals(tbAlign)) {
                            p.setAlignment(ParagraphAlignment.LEFT);
                        }
                    }

                    // Spacing & Indentation
                    StringBuilder pStyle = new StringBuilder("text-align: " + textAlign + "; " + paragraphLayoutStyle(p));
                    if (p.getIndentationLeft() > 0) {
                        pStyle.append(" margin-left: ").append(p.getIndentationLeft() / 20.0).append("pt;");
                    }
                    if (p.getIndentationRight() > 0) {
                        pStyle.append(" margin-right: ").append(p.getIndentationRight() / 20.0).append("pt;");
                    }
                    if (p.getIndentationFirstLine() > 0) {
                        pStyle.append(" text-indent: ").append(p.getIndentationFirstLine() / 20.0).append("pt;");
                    } else if (p.getIndentationHanging() > 0) {
                        pStyle.append(" text-indent: -").append(p.getIndentationHanging() / 20.0).append("pt;");
                    }

                    String numPrefix = getParagraphNumberingPrefix(p, numCounters);
                    String listClass = (numPrefix != null && !numPrefix.isEmpty()) ? " docx-list-item" : "";

                    int pTextLen = p.getText() != null ? p.getText().trim().length() : 0;
                    int estimatedLines = Math.max(1, (int) Math.ceil(pTextLen / 80.0));
                    double pBefore = p.getSpacingBefore() > 0 ? p.getSpacingBefore() / 20.0 : 6.0;
                    double pAfter = p.getSpacingAfter() > 0 ? p.getSpacingAfter() / 20.0 : 6.0;
                    double pHeight = estimatedLines * 13.0 * 1.25 + pBefore + pAfter;

                    boolean hasPageBreakBefore = paragraphHasExplicitPageBreak(p);
                    boolean sourcePageBreak = pi > 0 && !p.getRuns().isEmpty()
                            && (p.getRuns().get(0).getCTR().sizeOfLastRenderedPageBreakArray() > 0
                                || (p.getText().isBlank() && p.getRuns().stream().anyMatch(run -> run.getCTR().sizeOfLastRenderedPageBreakArray() > 0)));

                    boolean autoPageBreak = !hasPageBreakBefore && currentCumHeightPt > 720.0;

                    if (hasPageBreakBefore || sourcePageBreak || autoPageBreak) {
                        html.append("<div class=\"docx-page-break\" data-page-break=\"true\"");
                        if (sourcePageBreak && !hasPageBreakBefore) html.append(" data-source-break=\"true\"");
                        if (autoPageBreak && !sourcePageBreak) {
                            html.append(" data-auto-break=\"true\"");
                        }
                        html.append(" style=\"page-break-before: always; margin: 30px 0;\"><span style=\"display:none;\">[PAGE_BREAK]</span></div>");
                        currentCumHeightPt = pHeight;
                    } else {
                        currentCumHeightPt += pHeight;
                    }

                    html.append("<p class=\"docx-para ").append(headingClass).append(listClass)
                        .append("\" data-docx-style=\"").append(p.getStyle() != null ? escapeHtml(p.getStyle()) : "Normal")
                        .append("\" data-docx-contextual-spacing=\"").append("true".equals(paragraphAttribute(p, "contextualSpacing", "val")) || "1".equals(paragraphAttribute(p, "contextualSpacing", "val")))
                        .append("\" data-docx-keep-lines=\"").append(Set.of("true", "1", "on").contains(java.util.Objects.toString(paragraphAttribute(p, "keepLines", "val"), "false")))
                        .append("\" data-docx-widow-control=\"").append(!Set.of("false", "0", "off").contains(java.util.Objects.toString(paragraphAttribute(p, "widowControl", "val"), "true")))
                        .append("\" data-docx-ppr=\"").append(paragraphProperties(p)).append("\" data-p=\"").append(pi)
                        .append("\" style=\"").append(pStyle).append("\">");

                    if (numPrefix != null && !numPrefix.isEmpty()) {
                        html.append("<span class=\"docx-list-marker\" style=\"font-family: 'Times New Roman', serif; font-weight: inherit;\">")
                            .append(escapeHtmlPreservingSpaces(numPrefix))
                            .append("</span>");
                    }

                    List<XWPFRun> runs = p.getRuns();
                    boolean hasTextInRuns = false;
                    for (XWPFRun r : runs) {
                        String t = r.text();
                        if (t != null && !t.isEmpty()) {
                            hasTextInRuns = true;
                            break;
                        }
                    }

                    if (runs.isEmpty() || !hasTextInRuns) {
                        String text = p.getText();
                        String tbText = extractTextBoxText(p);
                        if (text != null && !text.isEmpty()) {
                            html.append("<span data-p=\"").append(pi)
                                .append("\" data-r=\"0\">")
                                .append(escapeHtmlPreservingSpaces(text)).append("</span>");
                        } else if (tbText != null && !tbText.isEmpty()) {
                            boolean anchoredTextBox = p.getCTP().xmlText().contains("position:absolute") || p.getCTP().xmlText().contains(":anchor");
                            html.append("<span data-p=\"").append(pi)
                                .append("\" data-r=\"0\" style=\"")
                                .append(anchoredTextBox ? ("position: absolute; " + ("right".equals(textAlign) ? "right: 0; " : "left: 0; ")) : "")
                                .append("font-style: italic; font-size: 11pt; font-family: 'Times New Roman', serif;\">")
                                .append(escapeHtmlPreservingSpaces(tbText)).append("</span>");
                        } else {
                            html.append("&nbsp;");
                        }
                    } else {
                        for (int ri = 0; ri < runs.size(); ri++) {
                            XWPFRun run = runs.get(ri);

                            // If a subsequent run has a page break (mid-paragraph page break)
                            if (ri > 0 && (runHasPageBreak(run) || run.getCTR().sizeOfLastRenderedPageBreakArray() > 0)) {
                                html.append("</p>");
                                html.append("<div class=\"docx-page-break\" data-page-break=\"true\"");
                                if (!runHasPageBreak(run)) html.append(" data-source-break=\"true\"");
                                html.append(" style=\"page-break-before: always; margin: 30px 0;\"><span style=\"display:none;\">[PAGE_BREAK]</span></div>");
                                html.append("<p class=\"docx-para ").append(headingClass)
                                    .append("\" data-p=\"").append(pi)
                                    .append("\" style=\"").append(pStyle).append("\">");
                            }

                            // Render embedded pictures in run (signatures, stamps, images)
                            List<XWPFPicture> pictures = run.getEmbeddedPictures();
                            if (pictures != null && !pictures.isEmpty()) {
                                for (XWPFPicture pic : pictures) {
                                    XWPFPictureData pData = pic.getPictureData();
                                    if (pData != null && pData.getData() != null && pData.getData().length > 0) {
                                        String b64 = Base64.getEncoder().encodeToString(pData.getData());
                                        String ext = pData.suggestFileExtension();
                                        String mime = "image/" + (ext != null ? ext.toLowerCase() : "png");
                                        double widthEmu = pic.getWidth();
                                        double heightEmu = pic.getDepth();
                                        int w = widthEmu > 0 ? (int) Math.round(widthEmu / 9525.0) : 194;
                                        int h = heightEmu > 0 ? (int) Math.round(heightEmu / 9525.0) : 124;
                                        if (w <= 10 || w > 800) w = 194;
                                        if (h <= 10 || h > 600) h = 124;
                                        html.append("<span data-p=\"").append(pi).append("\" data-r=\"").append(ri)
                                            .append("\" class=\"inline-block align-middle my-1\">")
                                            .append("<img src=\"data:").append(mime).append(";base64,").append(b64)
                                            .append("\" style=\"width: ").append(w).append("px; height: ").append(h).append("px; object-fit: contain;\"")
                                            .append(" class=\"docx-embedded-img inline-block rounded shadow-2xs border border-dashed border-emerald-300\"")
                                            .append(" alt=\"Chữ ký / Ảnh\" />")
                                            .append("</span>");
                                    }
                                }
                            }

                            String text = run.text();
                            if (text == null) text = "";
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
                                rStyle.append("font-size: inherit;");
                            }
                            String color = run.getColor();
                            if (color != null && !color.isEmpty() && !color.equalsIgnoreCase("auto")) {
                                rStyle.append("color: #").append(color).append(";");
                            }

                            String escaped = renderRunContent(run);
                            html.append("<span data-p=\"").append(pi)
                                .append("\" data-r=\"").append(ri)
                                .append("\" style=\"").append(rStyle).append("\">")
                                .append(escaped.isEmpty() ? "&nbsp;" : escaped)
                                .append("</span>");
                        }
                    }
                    String decLine = extractDecorativeLineHtml(p);
                    html.append("</p>");
                    if (decLine != null) html.append(decLine);

                } else if (elem.getElementType() == BodyElementType.TABLE) {
                    XWPFTable table = (XWPFTable) elem;
                    int ti = allTables.indexOf(table);
                    if (ti < 0) continue;
                    renderTableHtml(table, ti, doc, html, numCounters);
                    currentCumHeightPt += table.getRows().size() * 32.0;
                }
            }
        } catch (Exception e) {
            log.error("Failed to render preview HTML for template {}", templateId, e);
            throw new AppException(ErrorCode.TEMPLATE_NOT_FOUND);
        }
        html.append("</div>");
        org.jsoup.nodes.Document sourceHtml = org.jsoup.Jsoup.parseBodyFragment(html.toString());
        sourceHtml.outputSettings().prettyPrint(false);
        for (org.jsoup.nodes.Element element : sourceHtml.select("[data-docx-ppr], table[data-t], td[data-cell]")) {
            element.attr("data-docx-original-style", element.attr("style"));
            if (element.hasAttr("data-p")) element.attr("data-docx-source-p", element.attr("data-p"));
            if ("table".equals(element.tagName())) element.attr("data-docx-source-t", element.attr("data-t"));
        }
        for (org.jsoup.nodes.Element paragraph : sourceHtml.select("p[data-p]")) {
            paragraph.attr("data-docx-original-inner", Base64.getEncoder().encodeToString(
                    paragraph.html().getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        }
        return sanitizeWordHtml(sourceHtml.body().html());
    }

    // ── Save Field ────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public TemplateFieldResponse saveField(TemplateFieldSaveRequest req) {
        TemplateVersion version = getLatestVersion(req.getTemplateId());

        if (templateFieldRepository.existsByTemplateVersionIdAndFieldKey(version.getId(), req.getFieldKey())) {
            throw new AppException(ErrorCode.TEMPLATE_FIELD_OVERLAP);
        }

        if (req.getDataType() != TemplateFieldDataType.TABLE && req.getDataType() != TemplateFieldDataType.IMAGE && req.getTableIndex() == null) {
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
            formField.setFieldType(fit.iuh.innovation.entity.enums.FieldTypeEnum.valueOf(dataType.name()));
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
        List<TemplateField> fields = templateFieldRepository
                .findByTemplateVersionIdOrderByParagraphIndexAscRunIndexAscStartOffsetAsc(version.getId());
        if (!fields.isEmpty()) {
            return fields.stream().map(this::toResponse).collect(Collectors.toList());
        }

        if (("v2".equals(version.getEngineVersion()) || "v3".equals(version.getEngineVersion())) && version.getFieldsV2Json() != null && !version.getFieldsV2Json().isBlank()) {
            try {
                tools.jackson.databind.JsonNode root = objectMapper.readTree(version.getFieldsV2Json());
                if (root.isArray()) {
                    List<TemplateFieldResponse> list = new java.util.ArrayList<>();
                    for (int i = 0; i < root.size(); i++) {
                        tools.jackson.databind.JsonNode n = root.get(i);
                        String typeStr = n.path("type").asText("TEXT").toUpperCase();
                        TemplateFieldDataType dt;
                        try {
                            dt = TemplateFieldDataType.valueOf(typeStr);
                        } catch (Exception e) {
                            dt = TemplateFieldDataType.TEXT;
                        }
                        list.add(TemplateFieldResponse.builder()
                                .id(n.path("id").asText("v2-" + i))
                                .fieldKey(n.path("name").asText(n.path("fieldKey").asText("field_" + i)))
                                .label(n.path("label").asText(n.path("name").asText("Field " + (i + 1))))
                                .dataType(dt)
                                .tableColumns(n.has("tableColumns") ? n.get("tableColumns").toString() : null)
                                .build());
                    }
                    return list;
                }
            } catch (Exception ignored) {}
        }

        return java.util.Collections.emptyList();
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
            for (String markerPath : java.util.stream.Stream.of(v.getOriginalFilePath(), v.getCompiledFilePath())
                    .filter(java.util.Objects::nonNull).distinct().toList()) {
                if (!markerPath.equals(v.getFileKey())) {
                    try {
                        fileStorageService.delete(markerPath);
                    } catch (Exception ignored) {}
                }
            }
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

    private boolean isInsideValidBadge(org.jsoup.nodes.Element el) {
        org.jsoup.nodes.Element p = el.parent();
        while (p != null) {
            if (p.hasClass("template-variable-badge") || p.hasAttr("data-field-id")) {
                return true;
            }
            p = p.parent();
        }
        return false;
    }

    public String sanitizeWordHtml(String html) {
        if (html == null || html.isBlank()) return html;
        try {
            org.jsoup.nodes.Document doc = org.jsoup.Jsoup.parseBodyFragment(html);
            doc.outputSettings().prettyPrint(false);

            // 1. Remove all UI buttons, action toolbars, resize handles, drag indicators, UI toolbars
            doc.select("button, .badge-actions, .btn-wrap-options, .badge-resize-handle, .badge-move-handle, .badge-live-drag-coord, #inline-drag-indicator, .word-drag-indicator, .table-caption-bar, .table-toolbar, [data-ui-only]").remove();

            // 2. Remove lingering helper messages
            doc.select("*:containsOwn(Bấm vào đây để lọc danh sách biến)").forEach(el -> {
                if (el.select("table").isEmpty()) el.remove();
            });

            // 3. For any valid variable badge, strip rich UI children down to [fieldKey]
            for (org.jsoup.nodes.Element badge : doc.select(".template-variable-badge, [data-field-id]")) {
                String fieldKey = badge.attr("data-field-key");
                if (fieldKey.isBlank()) {
                    String text = badge.text();
                    java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\[([^\\]]+)\\]").matcher(text);
                    if (m.find()) {
                        fieldKey = m.group(1).trim();
                        badge.attr("data-field-key", fieldKey);
                    }
                }
                org.jsoup.nodes.Element img = badge.select("img").first();
                if (img != null && img.hasAttr("src") && !img.attr("src").isBlank()) {
                    if (!img.hasAttr("data-field-key") && !fieldKey.isBlank()) {
                        img.attr("data-field-key", fieldKey);
                    }
                    badge.empty();
                    badge.appendChild(img);
                } else {
                    badge.html("[" + fieldKey + "]");
                }
            }

            // 4. Remove any orphaned border-emerald-200 or badge fragment outside .template-variable-badge
            doc.select(".border-emerald-200, [class*='border-emerald'], .badge-dimension-indicator").forEach(el -> {
                if (!isInsideValidBadge(el)) {
                    el.remove();
                }
            });

            // 5. Trim leading empty paragraphs and leading breaks to prevent white space gap at header
            while (doc.body().firstElementChild() != null) {
                org.jsoup.nodes.Element first = doc.body().firstElementChild();
                if ("p".equalsIgnoreCase(first.tagName())) {
                    String text = first.text().replace("\u00a0", " ").trim();
                    boolean hasSpecial = !first.select("table, img, svg, [data-field-id], .template-variable-badge").isEmpty();
                    if (text.isEmpty() && !hasSpecial) {
                        first.remove();
                        continue;
                    }
                } else if (first.hasClass("docx-page-break") || "true".equalsIgnoreCase(first.attr("data-page-break"))) {
                    first.remove();
                    continue;
                }
                break;
            }

            return doc.body().html();
        } catch (Exception e) {
            log.warn("Failed to sanitize Word HTML: {}", e.getMessage());
            return html;
        }
    }

    @Override
    @Transactional
    public void saveWordContent(String templateId, String htmlContent) {
        TemplateVersion version = getLatestVersion(templateId);
        if (htmlContent == null || htmlContent.isBlank()) return;

        String sanitizedHtml = sanitizeWordHtml(htmlContent);

        // 1. Synchronize all Word HTML edits (deletions, text modifications, formatting, tables) into the underlying .docx file in MinIO
        try {
            Resource resource = fileStorageService.loadAsResource(version.getFileKey());
            try (XWPFDocument doc = new XWPFDocument(resource.getInputStream())) {
                List<TemplateField> allFields = templateFieldRepository
                        .findByTemplateVersionIdOrderByParagraphIndexAscRunIndexAscStartOffsetAsc(version.getId());

                DocxGenerator.syncHtmlToDocx(doc, sanitizedHtml, fileStorageService, allFields);

                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                doc.write(baos);
                byte[] updatedDocxBytes = baos.toByteArray();
                fileStorageService.store(new ByteArrayInputStream(updatedDocxBytes), "", version.getFileKey());

                FormTemplate formTemplate = version.getFormTemplate();
                if (formTemplate != null) {
                    formTemplate.setTemplateFilePath(version.getFileKey());
                    formTemplateRepository.save(formTemplate);
                }

                log.info("Synchronized Word HTML edits into underlying docx for template {}", templateId);
            }
        } catch (Exception e) {
            log.error("Could not sync HTML edits into docx for template {}: {}", templateId, e.getMessage(), e);
            throw new AppException(ErrorCode.TEMPLATE_FILE_UPLOAD_FAILED);
        }

        // 2. Only persist custom HTML to MinIO if DOCX synchronization succeeded
        String customHtmlKey = version.getFileKey() + ".custom.html";
        try (InputStream in = new ByteArrayInputStream(sanitizedHtml.getBytes(java.nio.charset.StandardCharsets.UTF_8))) {
            fileStorageService.store(in, "", customHtmlKey);
            log.info("Saved custom Word HTML for template {} at {}", templateId, customHtmlKey);
        } catch (Exception e) {
            log.error("Failed to store custom Word HTML for template {}", templateId, e);
            throw new AppException(ErrorCode.MINIO_UPLOAD_FAILED);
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
        if (req.getParagraphIndex() != null) field.setParagraphIndex(req.getParagraphIndex());
        if (req.getRunIndex() != null) field.setRunIndex(req.getRunIndex());
        if (req.getStartOffset() != null) field.setStartOffset(req.getStartOffset());
        if (req.getEndOffset() != null) field.setEndOffset(req.getEndOffset());
        if (req.getDataType() != null) {
            field.setDataType(req.getDataType());
        }
        if (req.getTableIndex() != null) {
            field.setTableIndex(req.getTableIndex());
        }
        if (req.getTableRowIndex() != null) {
            field.setTableRowIndex(req.getTableRowIndex());
        }
        if (req.getTableColumns() != null) {
            field.setTableColumns(req.getTableColumns());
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
        if (req.getTableColumns() != null) field.setTableColumns(req.getTableColumns());
        if (req.getDataType() != null) field.setDataType(req.getDataType());

        field = templateFieldRepository.save(field);
        syncFormField(field.getTemplateVersion().getFormTemplate(), field.getFieldKey(), field.getLabel(), field.getDataType(), field.getTableColumns(), field.getParagraphIndex());
        log.info("Updated position for field {}: p={}, r={}, t={}, row={}, cols={}",
                field.getFieldKey(), field.getParagraphIndex(), field.getRunIndex(), field.getTableIndex(), field.getTableRowIndex(), field.getTableColumns());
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
        try {
            byte[] docxBytesToProcess;
            try (InputStream in = resource.getInputStream()) {
                docxBytesToProcess = in.readAllBytes();
            }

            // Document generation is always derived directly from the immutable original docx template.
            // This preserves 100% of the document styles, tables, section properties, margins, and headers.

            try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(docxBytesToProcess))) {
            DocxGenerator.applySavedEditorLayout(doc, version.getFileKey(), fileStorageService, allFields);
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
            }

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
        TemplateVersion latest = templateVersionRepository
                .findTopByFormTemplateIdOrderByVersionNumberDesc(templateId)
                .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_VERSION_NOT_FOUND));
        return latest;
    }

    private TemplateFieldResponse toResponse(TemplateField f) {
        String tableCols = f.getTableColumns();
        if (f.getDataType() == TemplateFieldDataType.IMAGE && tableCols != null && !tableCols.isBlank()) {
            try {
                tools.jackson.databind.JsonNode n = objectMapper.readTree(tableCols);
                if (n.has("imageKey") && !n.get("imageKey").asText().isBlank()) {
                    String imgKey = n.get("imageKey").asText();
                    String freshUrl = fileStorageService.getPresignedUrl(imgKey, 60 * 24 * 7); // 7 days validity
                    if (freshUrl != null && !freshUrl.isBlank()) {
                        tools.jackson.databind.node.ObjectNode obj = (tools.jackson.databind.node.ObjectNode) n;
                        obj.put("imageUrl", freshUrl);
                        tableCols = objectMapper.writeValueAsString(obj);
                    }
                }
            } catch (Exception ignored) {}
        }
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
                .tableColumns(tableCols)
                .build();
    }

    private String paragraphProperties(XWPFParagraph p) {
        if (!p.getCTP().isSetPPr()) return "";
        return Base64.getEncoder().encodeToString(p.getCTP().getPPr().xmlText()
                .getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }

    private String paragraphAttribute(XWPFParagraph p, String tag, String attribute) {
        String value = xmlAttribute(p.getCTP().isSetPPr() ? p.getCTP().getPPr().getDomNode() : null, tag, attribute);
        if (value != null) return value;
        Set<String> visited = new HashSet<>();
        String styleId = p.getStyle() != null ? p.getStyle() : "Normal";
        while (styleId != null && visited.add(styleId) && p.getDocument().getStyles() != null) {
            XWPFStyle style = p.getDocument().getStyles().getStyle(styleId);
            if (style == null) break;
            value = xmlAttribute(style.getCTStyle().getDomNode(), tag, attribute);
            if (value != null) return value;
            styleId = style.getBasisStyleID();
        }
        return null;
    }

    private String xmlAttribute(org.w3c.dom.Node parent, String tag, String attribute) {
        if (parent == null) return null;
        if (tag.equals(parent.getLocalName()) && parent.getAttributes() != null) {
            org.w3c.dom.Node attr = parent.getAttributes().getNamedItemNS(
                    "http://schemas.openxmlformats.org/wordprocessingml/2006/main", attribute);
            if (attr != null) return attr.getNodeValue();
            if (Set.of("contextualSpacing", "widowControl", "keepLines").contains(tag)) return "true";
        }
        for (org.w3c.dom.Node child = parent.getFirstChild(); child != null; child = child.getNextSibling()) {
            String value = xmlAttribute(child, tag, attribute);
            if (value != null) return value;
        }
        return null;
    }

    private String paragraphLayoutStyle(XWPFParagraph p) {
        String line = paragraphAttribute(p, "spacing", "line");
        String rule = paragraphAttribute(p, "spacing", "lineRule");
        boolean fixedLine = "exact".equals(rule) || "atLeast".equals(rule);
        String lineHeight = fixedLine && line != null ? Double.parseDouble(line) / 20.0 + "pt" : "normal";
        String multiple = fixedLine ? "" : " --docx-line-multiple: " + (line == null ? 1.0 : Double.parseDouble(line) / 240.0) + ";";
        String before = paragraphAttribute(p, "spacing", "before");
        String after = paragraphAttribute(p, "spacing", "after");
        String size = paragraphAttribute(p, "sz", "val");
        double defaultSize = 12.0;
        if (p.getDocument().getStyles() != null && p.getDocument().getStyles().getDefaultRunStyle() != null
                && p.getDocument().getStyles().getDefaultRunStyle().getFontSizeAsDouble() != null) {
            defaultSize = p.getDocument().getStyles().getDefaultRunStyle().getFontSizeAsDouble();
        }
        return "line-height: " + lineHeight + ";" + multiple + " position: relative; min-height: 1em; white-space: pre-wrap; color: #000000; font-size: "
                + (size == null ? defaultSize : Double.parseDouble(size) / 2.0) + "pt; margin-top: "
                + (before == null ? 0 : Double.parseDouble(before) / 20.0) + "pt; margin-bottom: "
                + (after == null ? 0 : Double.parseDouble(after) / 20.0) + "pt;";
    }

    private String renderRunContent(XWPFRun run) {
        StringBuilder result = new StringBuilder();
        org.w3c.dom.Node node = run.getCTR().getDomNode().getFirstChild();
        while (node != null) {
            String name = node.getLocalName();
            if ("t".equals(name)) {
                org.w3c.dom.Node textNode = node.getFirstChild();
                while (textNode != null) {
                    result.append(escapeHtmlPreservingSpaces(textNode.getNodeValue()));
                    textNode = textNode.getNextSibling();
                }
            } else if ("tab".equals(name)) {
                result.append("<span data-docx-tab=\"true\" style=\"white-space: pre;\">&#9;</span>");
            } else if ("br".equals(name) || "cr".equals(name)) {
                org.w3c.dom.Node type = node.getAttributes().getNamedItemNS(
                        "http://schemas.openxmlformats.org/wordprocessingml/2006/main", "type");
                if (type == null || !"page".equals(type.getNodeValue())) result.append("<br/>");
            }
            node = node.getNextSibling();
        }
        String content = result.toString();
        String xml = run.getCTR().xmlText();
        if (xml.contains("val=\"superscript\"")) return "<sup>" + content + "</sup>";
        if (xml.contains("val=\"subscript\"")) return "<sub>" + content + "</sub>";
        return content;
    }

    private boolean runHasPageBreak(XWPFRun r) {
        if (r == null || r.getCTR() == null) return false;
        // Manual page breaks: <w:br w:type="page"/>
        if (r.getCTR().getBrList() != null) {
            for (org.openxmlformats.schemas.wordprocessingml.x2006.main.CTBr br : r.getCTR().getBrList()) {
                if (br.getType() != null && "page".equalsIgnoreCase(br.getType().toString())) {
                    return true;
                }
            }
        }
        // Cached lastRenderedPageBreak markers must not become hard breaks.

        return false;
    }

    private boolean paragraphHasExplicitPageBreak(XWPFParagraph p) {
        if (p == null) return false;
        if (p.isPageBreak()) return true;
        if (p.getRuns() != null && !p.getRuns().isEmpty()) {
            for (XWPFRun r : p.getRuns()) {
                if (runHasPageBreak(r)) return true;
                String t = r.text();
                if (t != null && !t.trim().isEmpty()) {
                    break;
                }
            }
        }
        return false;
    }

    private boolean isSignatureOrDateOrFootnoteParagraph(XWPFParagraph p) {
        if (p == null) return false;
        String t = p.getText();
        if (t == null || t.isBlank()) return false;
        t = t.trim();
        if (t.contains("---------------------------------")) return true;
        String lower = t.toLowerCase(Locale.ROOT);
        if (lower.contains("tác giả sáng kiến") || lower.contains("ky và ghi rõ") || lower.contains("ký và ghi rõ")
                || lower.contains("người làm đơn") || lower.contains("chủ tịch hội đồng") || lower.contains("thủ trưởng đơn vị")) {
            return true;
        }
        if (lower.contains("ngày") && (lower.contains("tháng") || lower.contains("…") || lower.contains("...") || lower.matches(".*năm\\s*\\d{4}.*"))) {
            return true;
        }
        return false;
    }

    private static class CellRenderInfo {
        int colspan = 1;
        int rowspan = 1;
        boolean skip = false;
        int startGridCol = 0;
        long dxaWidth = 0;
        double widthPct = 0.0;
    }

    private void renderTableHtml(XWPFTable table, int ti, XWPFDocument doc, StringBuilder html, Map<BigInteger, int[]> numCounters) {
        if (table == null) return;

        // Check if table starts on a new page
        boolean tableHasPageBreakBefore = false;
        boolean tableSourceBreak = false;
        if (!table.getRows().isEmpty()) {
            XWPFTableRow firstRow = table.getRow(0);
            if (!firstRow.getTableCells().isEmpty()) {
                XWPFTableCell firstCell = firstRow.getCell(0);
                if (!firstCell.getParagraphs().isEmpty()) {
                    XWPFParagraph cp0 = firstCell.getParagraphs().get(0);
                    if (cp0.isPageBreak()) {
                        tableHasPageBreakBefore = true;
                    } else if (cp0.getRuns() != null && !cp0.getRuns().isEmpty()) {
                        if (runHasPageBreak(cp0.getRuns().get(0))) {
                            tableHasPageBreakBefore = true;
                        } else if (ti > 0 && cp0.getRuns().get(0).getCTR().sizeOfLastRenderedPageBreakArray() > 0) {
                            tableHasPageBreakBefore = true;
                            tableSourceBreak = true;
                        }
                    }
                }
            }
        }
        if (tableHasPageBreakBefore && !org.jsoup.Jsoup.parseBodyFragment(html.toString()).text().isBlank()) {
            html.append("<div class=\"docx-page-break\" data-page-break=\"true\"");
            if (tableSourceBreak) html.append(" data-source-break=\"true\"");
            html.append(" style=\"page-break-before: always; margin: 30px 0;\"><span style=\"display:none;\">[PAGE_BREAK]</span></div>");
        }

        boolean hasBorders = isTableBordered(table, doc);
        String tableBorderCss = hasBorders ? "border: 1px solid #000000;" : "border: none;";
        String tableClass = hasBorders ? "docx-table docx-table-bordered custom-user-table" : "docx-table docx-table-borderless";
        String borderlessAttr = hasBorders ? "data-borderless=\"false\"" : "data-borderless=\"true\"";

        String tableWidth = "100%";
        String indent = "0pt";
        if (table.getCTTbl().getTblPr() != null) {
            CTTblPr properties = table.getCTTbl().getTblPr();
            if (properties.isSetTblW() && properties.getTblW().getW() != null) {
                double value = Double.parseDouble(properties.getTblW().getW().toString());
                if (properties.getTblW().getType() == STTblWidth.PCT && value > 0) tableWidth = value / 50.0 + "%";
                else if (properties.getTblW().getType() == STTblWidth.DXA && value > 0) tableWidth = value / 20.0 + "pt";
            }
            if (properties.isSetTblInd() && properties.getTblInd().getW() != null)
                indent = Double.parseDouble(properties.getTblInd().getW().toString()) / 20.0 + "pt";
        }
        StringBuilder tStyle = new StringBuilder("border-collapse: collapse; width: " + tableWidth
                + "; table-layout: fixed; margin: 0; margin-left: " + indent + "; " + tableBorderCss);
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

        // 1. Grid column widths from w:tblGrid or estimate from rows
        List<Long> gridColWidths = new ArrayList<>();
        long totalGridW = 0;
        if (table.getCTTbl() != null && table.getCTTbl().getTblGrid() != null) {
            List<CTTblGridCol> cols = table.getCTTbl().getTblGrid().getGridColList();
            if (cols != null) {
                for (CTTblGridCol col : cols) {
                    if (col.getW() != null) {
                        long w = (col.getW() instanceof Number) ? ((Number) col.getW()).longValue() : Long.parseLong(String.valueOf(col.getW()));
                        gridColWidths.add(w);
                        totalGridW += w;
                    }
                }
            }
        }

        List<XWPFTableRow> rows = table.getRows();
        if (gridColWidths.isEmpty()) {
            for (XWPFTableRow r : rows) {
                long curRowW = 0;
                List<Long> curRowColWs = new ArrayList<>();
                for (XWPFTableCell c : r.getTableCells()) {
                    long bw = 0;
                    try {
                        if (c.getCTTc() != null && c.getCTTc().getTcPr() != null && c.getCTTc().getTcPr().getTcW() != null) {
                            Object wObj = c.getCTTc().getTcPr().getTcW().getW();
                            if (wObj != null) {
                                bw = (wObj instanceof Number) ? ((Number) wObj).longValue() : Long.parseLong(String.valueOf(wObj));
                            }
                        }
                    } catch (Exception ignored) {}
                    curRowW += bw;
                    curRowColWs.add(bw);
                }
                if (curRowW > totalGridW) {
                    totalGridW = curRowW;
                    gridColWidths = curRowColWs;
                }
            }
        }

        // 2. Pre-calculate grid mapping, colspans, and rowspans (vMerge)
        List<List<CellRenderInfo>> tableCellInfo = new ArrayList<>();
        for (int ri = 0; ri < rows.size(); ri++) {
            XWPFTableRow row = rows.get(ri);
            List<XWPFTableCell> cells = row.getTableCells();
            List<CellRenderInfo> rowInfo = new ArrayList<>();
            int curGridCol = 0;

            for (int ci = 0; ci < cells.size(); ci++) {
                XWPFTableCell cell = cells.get(ci);
                CellRenderInfo info = new CellRenderInfo();
                info.startGridCol = curGridCol;

                // Read gridSpan (colspan)
                if (cell.getCTTc() != null && cell.getCTTc().getTcPr() != null && cell.getCTTc().getTcPr().getGridSpan() != null) {
                    CTDecimalNumber gs = cell.getCTTc().getTcPr().getGridSpan();
                    if (gs.getVal() != null) {
                        info.colspan = Math.max(1, gs.getVal().intValue());
                    }
                }

                // Read cell width
                long cDxa = 0;
                try {
                    if (cell.getCTTc() != null && cell.getCTTc().getTcPr() != null && cell.getCTTc().getTcPr().getTcW() != null) {
                        Object wObj = cell.getCTTc().getTcPr().getTcW().getW();
                        if (wObj != null) {
                            cDxa = (wObj instanceof Number) ? ((Number) wObj).longValue() : Long.parseLong(String.valueOf(wObj));
                        }
                    }
                } catch (Exception ignored) {}

                // Calculate percentage from gridColWidths or cDxa
                if (totalGridW > 0 && !gridColWidths.isEmpty()) {
                    long spanDxa = 0;
                    for (int k = info.startGridCol; k < info.startGridCol + info.colspan && k < gridColWidths.size(); k++) {
                        spanDxa += gridColWidths.get(k);
                    }
                    info.dxaWidth = spanDxa > 0 ? spanDxa : cDxa;
                    info.widthPct = (double) info.dxaWidth / totalGridW * 100.0;
                } else {
                    info.dxaWidth = cDxa;
                    info.widthPct = 100.0 / Math.max(1, cells.size());
                }

                curGridCol += info.colspan;
                rowInfo.add(info);
            }
            tableCellInfo.add(rowInfo);
        }

        // Pre-calculate vertical merges (vMerge)
        for (int ri = 0; ri < rows.size(); ri++) {
            XWPFTableRow row = rows.get(ri);
            List<XWPFTableCell> cells = row.getTableCells();
            for (int ci = 0; ci < cells.size(); ci++) {
                XWPFTableCell cell = cells.get(ci);
                CellRenderInfo info = tableCellInfo.get(ri).get(ci);

                if (cell.getCTTc() != null && cell.getCTTc().getTcPr() != null && cell.getCTTc().getTcPr().getVMerge() != null) {
                    CTVMerge vm = cell.getCTTc().getTcPr().getVMerge();
                    STMerge.Enum val = vm.getVal();
                    if (val == null || val == STMerge.CONTINUE) {
                        info.skip = true;
                    } else if (val == STMerge.RESTART) {
                        // Scan downward in subsequent rows
                        for (int nextRi = ri + 1; nextRi < rows.size(); nextRi++) {
                            boolean foundContinuation = false;
                            List<XWPFTableCell> nextCells = rows.get(nextRi).getTableCells();
                            for (int nextCi = 0; nextCi < nextCells.size(); nextCi++) {
                                CellRenderInfo nextInfo = tableCellInfo.get(nextRi).get(nextCi);
                                if (nextInfo.startGridCol == info.startGridCol) {
                                    XWPFTableCell nextCell = nextCells.get(nextCi);
                                    if (nextCell.getCTTc() != null && nextCell.getCTTc().getTcPr() != null && nextCell.getCTTc().getTcPr().getVMerge() != null) {
                                        STMerge.Enum nextVal = nextCell.getCTTc().getTcPr().getVMerge().getVal();
                                        if (nextVal == null || nextVal == STMerge.CONTINUE) {
                                            info.rowspan++;
                                            foundContinuation = true;
                                        }
                                    }
                                    break;
                                }
                            }
                            if (!foundContinuation) {
                                break;
                            }
                        }
                    }
                }
            }
        }

        // 3. Emit colgroup if gridColWidths present
        if (totalGridW > 0 && !gridColWidths.isEmpty()) {
            html.append("<colgroup>");
            for (Long colW : gridColWidths) {
                double pct = (double) colW / totalGridW * 100.0;
                html.append("<col style=\"width: ").append(String.format(java.util.Locale.US, "%.2f", pct)).append("%;\">");
            }
            html.append("</colgroup>");
        }

        for (int ri = 0; ri < rows.size(); ri++) {
            XWPFTableRow row = rows.get(ri);
            html.append("<tr data-t=\"").append(ti).append("\" data-row=\"").append(ri).append("\"");
            if (row.getHeight() > 0) html.append(" style=\"height: ").append(row.getHeight() / 20.0).append("pt;\"");
            html.append(">");
            List<XWPFTableCell> cells = row.getTableCells();

            for (int ci = 0; ci < cells.size(); ci++) {
                XWPFTableCell cell = cells.get(ci);
                CellRenderInfo info = tableCellInfo.get(ri).get(ci);
                if (info.skip) {
                    continue;
                }

                String cellBorderCss = extractCellBorderCss(cell, hasBorders);
                String vAlignCss = "top";
                if (cell.getVerticalAlignment() != null) {
                    switch (cell.getVerticalAlignment()) {
                        case CENTER:
                            vAlignCss = "middle";
                            break;
                        case BOTTOM:
                            vAlignCss = "bottom";
                            break;
                        default:
                            vAlignCss = "top";
                            break;
                    }
                }
                StringBuilder cStyle = new StringBuilder(cellBorderCss + " width: " + String.format(java.util.Locale.US, "%.1f", info.widthPct) + "%; padding: 0 5.4pt; vertical-align: " + vAlignCss + ";");
                String cellColor = cell.getColor();
                if (cellColor != null && !cellColor.isEmpty() && !cellColor.equalsIgnoreCase("auto")) {
                    cStyle.append(" background-color: #").append(cellColor).append(";");
                }

                String tcWAttr = (info.dxaWidth > 0) ? " data-tc-w=\"" + info.dxaWidth + "\"" : "";
                StringBuilder spanAttrs = new StringBuilder();
                if (info.colspan > 1) {
                    spanAttrs.append(" colspan=\"").append(info.colspan).append("\"");
                }
                if (info.rowspan > 1) {
                    spanAttrs.append(" rowspan=\"").append(info.rowspan).append("\"");
                }

                html.append("<td style=\"").append(cStyle).append("\" data-t=\"").append(ti)
                    .append("\" data-row=\"").append(ri)
                    .append("\" data-cell=\"").append(ci).append("\"")
                    .append(spanAttrs).append(tcWAttr).append(">");
                html.append("<span data-t=\"").append(ti)
                    .append("\" data-row=\"").append(ri)
                    .append("\" data-cell=\"").append(ci).append("\">");

                // Render nested tables if any
                List<XWPFTable> nestedTables = cell.getTables();
                if (nestedTables != null && !nestedTables.isEmpty()) {
                    for (int nti = 0; nti < nestedTables.size(); nti++) {
                        renderTableHtml(nestedTables.get(nti), ti * 100 + nti + 1, doc, html, numCounters);
                    }
                }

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
                            STJc.Enum jcVal = cp.getCTP().getPPr().getJc().getVal();
                            if (jcVal == STJc.CENTER) {
                                cpTextAlign = "center";
                            } else if (jcVal == STJc.RIGHT) {
                                cpTextAlign = "right";
                            } else if (jcVal == STJc.BOTH) {
                                cpTextAlign = "justify";
                            }
                        }
                        // For borderless layout tables (header & signatures), default cell contents to center alignment
                        if (!hasBorders && !"right".equals(cpTextAlign) && !"justify".equals(cpTextAlign)) {
                            cpTextAlign = "center";
                        }

                        String cNumPrefix = getParagraphNumberingPrefix(cp, numCounters);
                        String cListClass = (cNumPrefix != null && !cNumPrefix.isEmpty()) ? " docx-list-item" : "";
                        html.append("<div class=\"").append(cListClass)
                            .append("\" data-docx-ppr=\"").append(paragraphProperties(cp))
                            .append("\" data-t=\"").append(ti)
                            .append("\" data-row=\"").append(ri)
                            .append("\" data-cell=\"").append(ci)
                            .append("\" data-p=\"").append(cpi)
                            .append("\" style=\"text-align: ").append(cpTextAlign).append("; ")
                            .append(paragraphLayoutStyle(cp))
                            .append("\">");
                        if (cNumPrefix != null && !cNumPrefix.isEmpty()) {
                            html.append("<span class=\"docx-list-marker\" style=\"font-family: 'Times New Roman', serif; font-weight: inherit;\">")
                                .append(escapeHtmlPreservingSpaces(cNumPrefix))
                                .append("</span>");
                        }
                        List<XWPFRun> cRuns = cp.getRuns();
                        if (cRuns.isEmpty()) {
                            String cpText = cp.getText();
                            if (cpText != null) {
                                cpText = cpText.replaceFirst("^[\\t\\r\\n ]+", "").replaceFirst("[\\t\\r\\n ]+$", "");
                            }
                            if (cpText != null && !cpText.isEmpty()) {
                                boolean isBold = isRunBold(null, cp);
                                StringBuilder sStyle = new StringBuilder("font-family: 'Times New Roman', serif; font-size: 13pt;");
                                if (isBold) sStyle.append(" font-weight: bold;");
                                if (isRunItalic(null, cp)) sStyle.append(" font-style: italic;");
                                html.append("<span style=\"").append(sStyle).append("\">")
                                    .append(escapeHtml(cpText)).append("</span>");
                            } else {
                                html.append("&nbsp;");
                            }
                        } else {
                            for (int cri = 0; cri < cRuns.size(); cri++) {
                                XWPFRun cr = cRuns.get(cri);

                                // Render embedded pictures in table cell run
                                List<XWPFPicture> pictures = cr.getEmbeddedPictures();
                                if (pictures != null && !pictures.isEmpty()) {
                                    for (XWPFPicture pic : pictures) {
                                        XWPFPictureData pData = pic.getPictureData();
                                        if (pData != null && pData.getData() != null && pData.getData().length > 0) {
                                            String b64 = Base64.getEncoder().encodeToString(pData.getData());
                                            String ext = pData.suggestFileExtension();
                                            String mime = "image/" + (ext != null ? ext.toLowerCase() : "png");
                                            double widthEmu = pic.getWidth();
                                            double heightEmu = pic.getDepth();
                                            int w = widthEmu > 0 ? (int) Math.round(widthEmu / 9525.0) : 194;
                                            int h = heightEmu > 0 ? (int) Math.round(heightEmu / 9525.0) : 124;
                                            if (w <= 10 || w > 800) w = 194;
                                            if (h <= 10 || h > 600) h = 124;
                                            html.append("<span class=\"inline-block align-middle my-1\">")
                                                .append("<img src=\"data:").append(mime).append(";base64,").append(b64)
                                                .append("\" style=\"width: ").append(w).append("px; height: ").append(h).append("px; object-fit: contain;\"")
                                                .append(" class=\"docx-embedded-img inline-block rounded shadow-2xs border border-dashed border-emerald-300\"")
                                                .append(" alt=\"Chữ ký / Ảnh\" />")
                                                .append("</span>");
                                        }
                                    }
                                }

                                String crText = cr.text();
                                if (crText == null || crText.isEmpty()) continue;

                                StringBuilder crStyle = new StringBuilder();
                                boolean isBold = isRunBold(cr, cp);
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
                                else crStyle.append("font-size: inherit;");
                                String crColor = cr.getColor();
                                if (crColor != null && !crColor.isEmpty() && !crColor.equalsIgnoreCase("auto")) crStyle.append("color: #").append(crColor).append(";");

                                html.append("<span data-t=\"").append(ti)
                                    .append("\" data-row=\"").append(ri)
                                    .append("\" data-cell=\"").append(ci)
                                    .append("\" data-p=\"").append(cpi)
                                    .append("\" data-r=\"").append(cri)
                                    .append("\" style=\"").append(crStyle).append("\">")
                                    .append(renderRunContent(cr))
                                    .append("</span>");
                            }
                        }

                        // Inspect paragraph XML even when every run has empty text (DrawingML/VML).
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

    private boolean isTableBordered(XWPFTable table, XWPFDocument doc) {
        if (table == null || table.getCTTbl() == null) return false;

        // 1. Direct table borders in tblPr
        try {
            if (table.getCTTbl().getTblPr() != null && table.getCTTbl().getTblPr().getTblBorders() != null) {
                CTTblBorders b = table.getCTTbl().getTblPr().getTblBorders();
                if (isBorderVisible(b.getTop()) || isBorderVisible(b.getBottom()) || 
                    isBorderVisible(b.getInsideH()) || isBorderVisible(b.getInsideV()) ||
                    isBorderVisible(b.getLeft()) || isBorderVisible(b.getRight())) {
                    return true;
                }
                if (isBorderExplicitlyNone(b.getTop()) && isBorderExplicitlyNone(b.getInsideH())) {
                    return false;
                }
            }
        } catch (Exception ignored) {}

        // 2. Direct cell borders in any cell
        try {
            for (XWPFTableRow row : table.getRows()) {
                for (XWPFTableCell cell : row.getTableCells()) {
                    if (cell.getCTTc() != null && cell.getCTTc().getTcPr() != null && cell.getCTTc().getTcPr().getTcBorders() != null) {
                        CTTcBorders tcB = cell.getCTTc().getTcPr().getTcBorders();
                        if (isBorderVisible(tcB.getTop()) || isBorderVisible(tcB.getBottom()) ||
                            isBorderVisible(tcB.getLeft()) || isBorderVisible(tcB.getRight())) {
                            return true;
                        }
                    }
                }
            }
        } catch (Exception ignored) {}

        // 3. Table Style: check style name or style definition
        String styleId = table.getStyleID();
        if ((styleId == null || styleId.isBlank()) && table.getCTTbl().getTblPr() != null && table.getCTTbl().getTblPr().isSetTblStyle()) {
            styleId = table.getCTTbl().getTblPr().getTblStyle().getVal();
        }

        if (styleId != null && !styleId.isBlank()) {
            String sLower = styleId.toLowerCase();
            if (sLower.contains("grid") || sLower.contains("bang") || sLower.contains("libang") || sLower.contains("shading") || sLower.contains("list")) {
                if (!sLower.contains("normal") && !sLower.contains("thngthng")) {
                    return true;
                }
            }

            try {
                if (doc != null && doc.getStyles() != null) {
                    XWPFStyle style = doc.getStyles().getStyle(styleId);
                    if (style != null && style.getCTStyle() != null && style.getCTStyle().getTblPr() != null && style.getCTStyle().getTblPr().getTblBorders() != null) {
                        CTTblBorders sb = style.getCTStyle().getTblPr().getTblBorders();
                        if (isBorderVisible(sb.getTop()) || isBorderVisible(sb.getBottom()) || 
                            isBorderVisible(sb.getInsideH()) || isBorderVisible(sb.getInsideV()) ||
                            isBorderVisible(sb.getLeft()) || isBorderVisible(sb.getRight())) {
                            return true;
                        }
                    }
                }
            } catch (Exception ignored) {}
        }

        // 4. Structural data table heuristic:
        // Any table with 3 or more columns, or with 2+ rows and 2+ columns (unless 2-col layout) is a data table
        int rowCount = table.getRows().size();
        int colCount = (rowCount > 0 && table.getRow(0).getTableCells() != null) ? table.getRow(0).getTableCells().size() : 0;
        int gridColCount = (table.getCTTbl() != null && table.getCTTbl().getTblGrid() != null && table.getCTTbl().getTblGrid().getGridColList() != null)
                ? table.getCTTbl().getTblGrid().getGridColList().size() : colCount;
        if (colCount >= 3 || gridColCount >= 3) {
            return true;
        }

        return false;
    }

    private boolean isBorderVisible(org.openxmlformats.schemas.wordprocessingml.x2006.main.CTBorder b) {
        if (b == null) return false;
        org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.Enum val = b.getVal();
        return val != null && val != org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.NONE 
                && val != org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.NIL;
    }

    private boolean isBorderExplicitlyNone(org.openxmlformats.schemas.wordprocessingml.x2006.main.CTBorder b) {
        if (b == null) return false;
        org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.Enum val = b.getVal();
        return val == org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.NONE 
                || val == org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.NIL;
    }

    private String extractCellBorderCss(XWPFTableCell cell, boolean tableHasBorders) {
        org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcBorders tcBorders = null;
        try {
            if (cell.getCTTc() != null && cell.getCTTc().getTcPr() != null && cell.getCTTc().getTcPr().getTcBorders() != null) {
                tcBorders = cell.getCTTc().getTcPr().getTcBorders();
            }
        } catch (Exception ignored) {}

        if (tcBorders != null) {
            StringBuilder sb = new StringBuilder();
            appendBorderSide(sb, "bottom", tcBorders.getBottom(), tableHasBorders);
            appendBorderSide(sb, "top", tcBorders.getTop(), tableHasBorders);
            appendBorderSide(sb, "left", tcBorders.getLeft(), tableHasBorders);
            appendBorderSide(sb, "right", tcBorders.getRight(), tableHasBorders);
            if (sb.length() > 0) {
                return sb.toString();
            }
        }

        if (tableHasBorders) {
            return "border: 1px solid #000000;";
        } else {
            return "border: none;";
        }
    }

    private void appendBorderSide(StringBuilder sb, String side, org.openxmlformats.schemas.wordprocessingml.x2006.main.CTBorder b, boolean tableHasBorders) {
        if (b == null) {
            if (tableHasBorders) {
                sb.append("border-").append(side).append(": 1px solid #000000; ");
            } else {
                sb.append("border-").append(side).append(": none; ");
            }
            return;
        }

        org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.Enum val = b.getVal();
        if (val == null || val == org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.NONE || val == org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.NIL) {
            sb.append("border-").append(side).append(": none; ");
            return;
        }

        double szPt = 1.0;
        try {
            if (b.getSz() != null) {
                szPt = b.getSz().doubleValue() / 8.0;
                if (szPt < 0.5) szPt = 0.5;
            }
        } catch (Exception ignored) {}

        String colorHex = "000000";
        try {
            if (b.isSetColor() && b.getColor() != null) {
                String cStr = String.valueOf(b.getColor()).trim();
                if (!cStr.isEmpty() && !cStr.equalsIgnoreCase("auto")) {
                    colorHex = cStr.startsWith("#") ? cStr.substring(1) : cStr;
                }
            }
        } catch (Exception ignored) {}

        String style = "solid";
        if (val == org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.DASHED) style = "dashed";
        else if (val == org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.DOTTED) style = "dotted";
        else if (val == org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.DOUBLE) style = "double";

        sb.append("border-").append(side).append(": ")
          .append(String.format(java.util.Locale.US, "%.1f", szPt)).append("pt ")
          .append(style).append(" #").append(colorHex).append("; ");
    }

    private double parseLengthToPt(double val, String unit) {
        if (unit == null || unit.isBlank() || "pt".equalsIgnoreCase(unit)) return val;
        unit = unit.toLowerCase();
        switch (unit) {
            case "in": return val * 72.0;
            case "cm": return val * 28.3465;
            case "mm": return val * 2.83465;
            case "px": return val * 0.75;
            default: return val;
        }
    }

    private double extractDecorativeLineWidthFromXml(String xml) {
        if (xml == null || xml.isBlank()) return 0.0;
        java.util.regex.Matcher mFrom = java.util.regex.Pattern.compile("from=\"\\s*([0-9.]+)\\s*(pt|in|cm|mm|px)?", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(xml);
        java.util.regex.Matcher mTo = java.util.regex.Pattern.compile("to=\"\\s*([0-9.]+)\\s*(pt|in|cm|mm|px)?", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(xml);
        if (mFrom.find() && mTo.find()) {
            try {
                double x1 = parseLengthToPt(Double.parseDouble(mFrom.group(1)), mFrom.group(2));
                double x2 = parseLengthToPt(Double.parseDouble(mTo.group(1)), mTo.group(2));
                double diff = Math.abs(x2 - x1);
                if (diff > 0) return diff;
            } catch (Exception ignored) {}
        }
        // Support width in style attributes: width: 150.2pt, width: 2in, etc.
        java.util.regex.Matcher mWidth = java.util.regex.Pattern.compile("(?:style=\"[^\"]*|\\b)width:\\s*([0-9.]+)\\s*(pt|in|cm|mm|px)?", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(xml);
        if (mWidth.find()) {
            try {
                double w = parseLengthToPt(Double.parseDouble(mWidth.group(1)), mWidth.group(2));
                if (w > 0) return w;
            } catch (Exception ignored) {}
        }
        // Support DrawingML extent: <a:ext cx="1905000" cy="0"/> or <wp:extent cx="1905000" cy="0"/>
        java.util.regex.Matcher mCx = java.util.regex.Pattern.compile("(?:<[\\w:]*extent|<[\\w:]*ext)[^>]*\\bcx=\"(\\d+)\"", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(xml);
        if (mCx.find()) {
            try {
                long emu = Long.parseLong(mCx.group(1));
                if (emu > 0) return emu / 12700.0;
            } catch (Exception ignored) {}
        }
        return 0.0;
    }

    private boolean isActualDecorativeLineXml(String xml) {
        if (xml == null || xml.isBlank()) return false;
        // Strictly exclude text boxes, pictures, and standard shapes
        if (xml.contains("txbx") || xml.contains("txbxContent") || xml.contains("textbox")
                || xml.contains("Text Box") || xml.contains("_x0000_t202")
                || xml.contains("blip") || xml.contains("imagedata") || xml.contains("<pic:pic") || xml.contains("<w:pic>") || xml.contains("<w:pic ")) {
            return false;
        }
        // Must contain a real line indicator - DO NOT match w:line which is paragraph line spacing
        if (xml.contains("<v:line") || xml.contains("<line ") || xml.contains(":line ") || xml.contains(":line>") 
                || xml.contains("prst=\"line\"") || xml.contains("prst=\"straightConnector1\"")
                || xml.contains("Straight Connector") || xml.contains("type=\"#_x0000_t32\"")
                || xml.contains("type=\"#_x0000_t20\"")) {
            return true;
        }
        return false;
    }

    private String extractTextBoxAlignment(XWPFParagraph p) {
        if (p == null || p.getCTP() == null) return null;
        String xml = p.getCTP().xmlText();
        if (!xml.contains("txbxContent") && !xml.contains("textbox") && !xml.contains("Text Box")) return null;
        if (xml.contains("val=\"right\"") || xml.contains("text-align:right")) {
            return "right";
        }
        if (xml.contains("val=\"center\"") || xml.contains("text-align:center")) {
            return "center";
        }
        java.util.regex.Matcher mOffset = java.util.regex.Pattern.compile("<(?:\\w+:)?posOffset>(\\d+)</(?:\\w+:)?posOffset>").matcher(xml);
        if (mOffset.find()) {
            try {
                long offset = Long.parseLong(mOffset.group(1));
                if (offset > 2500000L) {
                    return "right";
                }
            } catch (Exception ignored) {}
        }
        java.util.regex.Matcher mMargin = java.util.regex.Pattern.compile("margin-left:\\s*([0-9.]+)pt", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(xml);
        if (mMargin.find()) {
            try {
                double ml = Double.parseDouble(mMargin.group(1));
                if (ml > 200.0) {
                    return "right";
                }
            } catch (Exception ignored) {}
        }
        return null;
    }

    private String extractTextBoxText(XWPFParagraph p) {
        if (p == null || p.getCTP() == null) return null;
        String xml = p.getCTP().xmlText();
        if (!xml.contains("txbxContent") && !xml.contains("textbox")) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("<(?:\\w+:)?txbxContent[^>]*>(.*?)</(?:\\w+:)?txbxContent>", java.util.regex.Pattern.DOTALL).matcher(xml);
        if (m.find()) {
            String content = m.group(1);
            java.util.regex.Matcher mt = java.util.regex.Pattern.compile("<(?:\\w+:)?t[^>]*>(.*?)</(?:\\w+:)?t>", java.util.regex.Pattern.DOTALL).matcher(content);
            StringBuilder sb = new StringBuilder();
            while (mt.find()) {
                sb.append(mt.group(1));
            }
            String res = sb.toString().trim();
            if (!res.isEmpty()) return res;
        }
        return null;
    }

    private String extractDecorativeLineHtml(XWPFParagraph p) {
        if (p == null) return null;
        boolean hasLine = false;
        double lineWidthPt = 0;

        for (XWPFRun r : p.getRuns()) {
            if (r.getCTR() != null) {
                String xml = r.getCTR().xmlText();
                if (isActualDecorativeLineXml(xml)) {
                    hasLine = true;
                    lineWidthPt = extractDecorativeLineWidthFromXml(xml);
                    break;
                }
            }
        }

        if (!hasLine && p.getCTP() != null) {
            String pXml = p.getCTP().xmlText();
            if (isActualDecorativeLineXml(pXml)) {
                hasLine = true;
                lineWidthPt = extractDecorativeLineWidthFromXml(pXml);
            } else if (pXml.contains("pBdr") && (pXml.contains("<w:bottom") || pXml.contains(":bottom"))) {
                hasLine = true;
                lineWidthPt = 110.0;
            }
        }

        // Also check Apache POI CTPBdr
        if (!hasLine && p.getCTP() != null && p.getCTP().getPPr() != null && p.getCTP().getPPr().isSetPBdr()) {
            try {
                org.openxmlformats.schemas.wordprocessingml.x2006.main.CTPBdr pBdr = p.getCTP().getPPr().getPBdr();
                if (pBdr.isSetBottom()) {
                    org.openxmlformats.schemas.wordprocessingml.x2006.main.CTBorder b = pBdr.getBottom();
                    if (b.getVal() != null && b.getVal() != org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.NONE && b.getVal() != org.openxmlformats.schemas.wordprocessingml.x2006.main.STBorder.NIL) {
                        hasLine = true;
                        lineWidthPt = 110.0;
                    }
                }
            } catch (Exception ignored) {}
        }

        if (!hasLine) return null;

        // Calibrate header rules using cell context; preserve source widths elsewhere.
        String combinedText = (p.getText() != null ? p.getText() : "").toLowerCase(java.util.Locale.ROOT);
        if (p.getBody() instanceof org.apache.poi.xwpf.usermodel.XWPFTableCell cell) {
            combinedText += " " + cell.getText().toLowerCase(java.util.Locale.ROOT);
        }
        if (combinedText.contains("độc lập") || combinedText.contains("hạnh phúc")
                || combinedText.contains("doc lap") || combinedText.contains("hanh phuc")) {
            lineWidthPt = lineWidthPt > 0 ? Math.clamp(lineWidthPt, 150.0, 165.0) : 156.0;
        } else if (combinedText.contains("tên đơn vị") || combinedText.contains("ten don vi")
                || combinedText.contains("công nghiệp") || combinedText.contains("cong nghiep")
                || combinedText.contains("cơ quan") || combinedText.contains("khoa") || combinedText.contains("viện")) {
            lineWidthPt = lineWidthPt > 0 ? Math.clamp(lineWidthPt, 70.0, 90.0) : 80.0;
        } else if (lineWidthPt <= 0) {
            lineWidthPt = 80.0;
        }

        int widthPx = (int) Math.round(lineWidthPt * 1.33);
        if (widthPx < 40) widthPx = 80;
        if (widthPx > 350) widthPx = 250;

        return "<div class=\"docx-vml-line\" data-vml-line=\"true\" data-line-width-pt=\"" + String.format(java.util.Locale.US, "%.1f", lineWidthPt)
                + "\" style=\"border-bottom: 1.5px solid #000000; width: " + widthPx + "px; max-width: 85%; margin: 3px auto 4px auto; height: 1px;\"></div>";
    }

    private Boolean getExplicitFormatting(String rPrXml, String tagName) {
        if (rPrXml == null || rPrXml.isEmpty()) return null;
        java.util.regex.Pattern p = java.util.regex.Pattern.compile("<(?:\\w+:)?" + tagName + "(?:/|\\s|>)", java.util.regex.Pattern.CASE_INSENSITIVE);
        java.util.regex.Matcher m = p.matcher(rPrXml);
        if (m.find()) {
            int start = m.start();
            int end = rPrXml.indexOf('>', start);
            if (end > start) {
                String tagContent = rPrXml.substring(start, end + 1).toLowerCase(java.util.Locale.ROOT);
                if (tagContent.contains("val=\"0\"") || tagContent.contains("val=\"false\"") || tagContent.contains("val=\"off\"") || tagContent.contains("val=\"none\"")) {
                    return Boolean.FALSE;
                }
            }
            return Boolean.TRUE;
        }
        return null;
    }

    private boolean checkXmlForTag(String xml, String tagName) {
        if (xml == null || xml.isEmpty()) return false;
        Boolean explicit = getExplicitFormatting(xml, tagName);
        return Boolean.TRUE.equals(explicit);
    }

    private boolean isRunBold(XWPFRun run, XWPFParagraph para) {
        if (run != null) {
            if (run.isBold()) return true;
            if (run.getCTR() != null) {
                String rPrXml = run.getCTR().isSetRPr() ? run.getCTR().getRPr().xmlText() : null;
                if (rPrXml != null) {
                    Boolean explicit = getExplicitFormatting(rPrXml, "b");
                    if (explicit != null) {
                        return explicit;
                    }
                    if (rPrXml.contains("rStyle") && para != null && para.getDocument() != null && para.getDocument().getStyles() != null) {
                        java.util.regex.Matcher m = java.util.regex.Pattern.compile("<(?:\\w+:)?rStyle[^>]*val=\"([^\"]+)\"", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(rPrXml);
                        if (m.find()) {
                            XWPFStyle s = para.getDocument().getStyles().getStyle(m.group(1));
                            if (s != null && s.getCTStyle() != null && s.getCTStyle().getRPr() != null) {
                                Boolean styleExplicit = getExplicitFormatting(s.getCTStyle().getRPr().xmlText(), "b");
                                if (styleExplicit != null) {
                                    return styleExplicit;
                                }
                            }
                        }
                    }
                }
            }
        }

        if (para != null) {
            String style = para.getStyle();
            if (style != null) {
                String s = style.toLowerCase(java.util.Locale.ROOT);
                if (s.equals("heading 1") || s.equals("heading1") || s.equals("tiêu đề 1") || s.equals("tieude1")
                        || s.equals("heading 2") || s.equals("heading2") || s.equals("tiêu đề 2") || s.equals("tieude2")
                        || s.equals("title") || s.equals("tiêu đề")) {
                    return true;
                }
                if (para.getDocument() != null && para.getDocument().getStyles() != null) {
                    try {
                        XWPFStyle pStyle = para.getDocument().getStyles().getStyle(style);
                        if (pStyle != null && pStyle.getCTStyle() != null && pStyle.getCTStyle().getRPr() != null) {
                            Boolean pStyleBold = getExplicitFormatting(pStyle.getCTStyle().getRPr().xmlText(), "b");
                            if (Boolean.TRUE.equals(pStyleBold)) {
                                return true;
                            }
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
            if (run.getCTR() != null) {
                String rPrXml = run.getCTR().isSetRPr() ? run.getCTR().getRPr().xmlText() : null;
                if (rPrXml != null) {
                    Boolean explicit = getExplicitFormatting(rPrXml, "i");
                    if (explicit != null) {
                        return explicit;
                    }
                    if (rPrXml.contains("rStyle") && para != null && para.getDocument() != null && para.getDocument().getStyles() != null) {
                        java.util.regex.Matcher m = java.util.regex.Pattern.compile("<(?:\\w+:)?rStyle[^>]*val=\"([^\"]+)\"", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(rPrXml);
                        if (m.find()) {
                            XWPFStyle s = para.getDocument().getStyles().getStyle(m.group(1));
                            if (s != null && s.getCTStyle() != null && s.getCTStyle().getRPr() != null) {
                                Boolean styleExplicit = getExplicitFormatting(s.getCTStyle().getRPr().xmlText(), "i");
                                if (styleExplicit != null) {
                                    return styleExplicit;
                                }
                            }
                        }
                    }
                }
            }
        }

        if (para != null) {
            String style = para.getStyle();
            if (style != null && para.getDocument() != null && para.getDocument().getStyles() != null) {
                try {
                    XWPFStyle pStyle = para.getDocument().getStyles().getStyle(style);
                    if (pStyle != null && pStyle.getCTStyle() != null && pStyle.getCTStyle().getRPr() != null) {
                        Boolean pStyleItalic = getExplicitFormatting(pStyle.getCTStyle().getRPr().xmlText(), "i");
                        if (Boolean.TRUE.equals(pStyleItalic)) {
                            return true;
                        }
                    }
                } catch (Exception ignored) {}
            }
        }
        return false;
    }

    private String escapeHtml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private String escapeHtmlPreservingSpaces(String s) {
        if (s == null) return "";
        String escaped = escapeHtml(s);
        if (!escaped.contains(" ")) return escaped;

        StringBuilder sb = new StringBuilder(escaped.length() + 32);
        boolean inSpaceRun = false;
        for (int i = 0; i < escaped.length(); i++) {
            char c = escaped.charAt(i);
            if (c == ' ') {
                if (inSpaceRun || i == 0 || i == escaped.length() - 1) {
                    sb.append("&nbsp;");
                } else {
                    sb.append(' ');
                }
                inSpaceRun = true;
            } else {
                sb.append(c);
                inSpaceRun = false;
            }
        }
        return sb.toString();
    }

    private static String getParagraphNumberingPrefix(XWPFParagraph p, Map<BigInteger, int[]> numCounters) {
        if (p == null || p.getNumID() == null) {
            return null;
        }
        BigInteger numId = p.getNumID();
        int ilvl = p.getNumIlvl() != null ? p.getNumIlvl().intValue() : 0;
        if (ilvl < 0) ilvl = 0;
        if (ilvl > 9) ilvl = 9;

        String fmt = p.getNumFmt();
        String lvlText = p.getNumLevelText();

        if (fmt == null) {
            fmt = "bullet";
        }

        if ("bullet".equalsIgnoreCase(fmt)) {
            if (lvlText != null && !lvlText.isEmpty()) {
                if (lvlText.equals("-") || lvlText.equals("–") || lvlText.equals("—")) {
                    return "- ";
                }
                if (lvlText.equals("o")) {
                    return "o ";
                }
                if (lvlText.equals("•") || lvlText.equals("") || lvlText.equals("\uF0B7") || lvlText.equals("\uF0A7")) {
                    return "• ";
                }
                return lvlText + " ";
            }
            return "- ";
        }

        // Numeric / Decimal / Alphabet / Roman
        int[] counters = numCounters.computeIfAbsent(numId, k -> new int[10]);
        counters[ilvl]++;
        for (int l = ilvl + 1; l < 10; l++) {
            counters[l] = 0;
        }

        if (lvlText != null && !lvlText.isEmpty()) {
            String res = lvlText;
            for (int l = 0; l <= ilvl; l++) {
                String token = "%" + (l + 1);
                if (res.contains(token)) {
                    int val = counters[l];
                    String rep = formatNumberValue(val, fmt);
                    res = res.replace(token, rep);
                }
            }
            return res + " ";
        }

        return formatNumberValue(counters[ilvl], fmt) + ". ";
    }

    private static String formatNumberValue(int val, String fmt) {
        if (val <= 0) val = 1;
        if ("lowerLetter".equalsIgnoreCase(fmt)) {
            return String.valueOf((char) ('a' + (val - 1) % 26));
        }
        if ("upperLetter".equalsIgnoreCase(fmt)) {
            return String.valueOf((char) ('A' + (val - 1) % 26));
        }
        if ("lowerRoman".equalsIgnoreCase(fmt)) {
            return toRoman(val).toLowerCase(Locale.ROOT);
        }
        if ("upperRoman".equalsIgnoreCase(fmt)) {
            return toRoman(val);
        }
        return String.valueOf(val);
    }

    private static String toRoman(int num) {
        String[] m = {"", "M", "MM", "MMM"};
        String[] c = {"", "C", "CC", "CCC", "CD", "D", "DC", "DCC", "DCCC", "CM"};
        String[] x = {"", "X", "XX", "XXX", "XL", "L", "LX", "LXX", "LXXX", "XC"};
        String[] i = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX"};
        return m[num / 1000] + c[(num % 1000) / 100] + x[(num % 100) / 10] + i[num % 10];
    }

    private String getCurrentUserId() {
        try {
            return SecurityContextHolder.getContext().getAuthentication().getName();
        } catch (Exception e) {
            return null;
        }
    }
}
