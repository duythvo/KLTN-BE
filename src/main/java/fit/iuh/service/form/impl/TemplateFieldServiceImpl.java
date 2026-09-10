package fit.iuh.service.form.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import fit.iuh.configuration.StorageProperties;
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
import org.apache.xmlbeans.XmlObject;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTR;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTRPr;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTRow;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTc;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTTcPr;

import org.springframework.core.io.Resource;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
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
    FileStorageService fileStorageService;
    StorageProperties storageProperties;
    ObjectMapper objectMapper;


    // ── Preview HTML ──────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public String renderPreviewHtml(String templateId) {
        TemplateVersion version = getLatestVersion(templateId);
        Resource resource = fileStorageService.loadAsResource(version.getFileKey());

        StringBuilder html = new StringBuilder("<div class=\"docx-runs-preview\">");
        try (XWPFDocument doc = new XWPFDocument(resource.getInputStream())) {
            List<XWPFParagraph> paragraphs = doc.getParagraphs();
            for (int pi = 0; pi < paragraphs.size(); pi++) {
                XWPFParagraph p = paragraphs.get(pi);
                html.append("<p class=\"docx-para\" data-p=\"").append(pi).append("\">");
                List<XWPFRun> runs = p.getRuns();
                if (runs.isEmpty()) {
                    String text = p.getText();
                    if (text != null && !text.isEmpty()) {
                        html.append("<span data-p=\"").append(pi)
                            .append("\" data-r=\"0\">")
                            .append(escapeHtml(text)).append("</span>");
                    }
                } else {
                    for (int ri = 0; ri < runs.size(); ri++) {
                        XWPFRun run = runs.get(ri);
                        String text = run.text();
                        if (text == null || text.isEmpty()) text = run.toString();
                        if (text == null) text = "";
                        String escaped = escapeHtml(text);
                        html.append("<span data-p=\"").append(pi)
                            .append("\" data-r=\"").append(ri)
                            .append("\">").append(escaped).append("</span>");
                    }
                }
                html.append("</p>");
            }


            // Tables
            List<XWPFTable> tables = doc.getTables();
            for (int ti = 0; ti < tables.size(); ti++) {
                XWPFTable table = tables.get(ti);
                html.append("<table class=\"docx-table\" data-t=\"").append(ti).append("\">");
                List<XWPFTableRow> rows = table.getRows();
                for (int ri = 0; ri < rows.size(); ri++) {
                    html.append("<tr data-t=\"").append(ti).append("\" data-row=\"").append(ri).append("\">");
                    List<XWPFTableCell> cells = rows.get(ri).getTableCells();
                    for (int ci = 0; ci < cells.size(); ci++) {
                        html.append("<td><span data-t=\"").append(ti)
                            .append("\" data-row=\"").append(ri)
                            .append("\" data-cell=\"").append(ci).append("\">")
                            .append(escapeHtml(cells.get(ci).getText()))
                            .append("</span></td>");
                    }
                    html.append("</tr>");
                }
                html.append("</table>");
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

        if (req.getDataType() != TemplateFieldDataType.TABLE) {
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
    public void applyFieldsToDoc(XWPFDocument doc, List<TemplateField> allFields, Map<String, Object> data) {
        if (allFields == null || allFields.isEmpty()) return;

        List<TemplateField> textFields = allFields.stream()
                .filter(f -> f.getDataType() != TemplateFieldDataType.TABLE)
                .sorted(Comparator.comparingInt(TemplateField::getParagraphIndex).reversed()
                        .thenComparingInt(TemplateField::getRunIndex).reversed()
                        .thenComparingInt(TemplateField::getStartOffset).reversed())
                .collect(Collectors.toList());

        for (TemplateField field : textFields) {
            applyTextFieldToDoc(doc, field, data);
        }

        List<TemplateField> tableFields = allFields.stream()
                .filter(f -> f.getDataType() == TemplateFieldDataType.TABLE)
                .collect(Collectors.toList());

        for (TemplateField field : tableFields) {
            applyTableFieldToDoc(doc, field, data);
        }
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

            applyFieldsToDoc(doc, allFields, data);

            // Write docx
            ByteArrayOutputStream docxOut = new ByteArrayOutputStream();
            doc.write(docxOut);
            byte[] docxBytes = docxOut.toByteArray();


            // Upload docx to MinIO
            String docId = UUID.randomUUID().toString();
            String subDir = storageProperties.getGeneratedDir() + "/" + docId;
            String docxKey = fileStorageService.store(
                    new ByteArrayInputStream(docxBytes), subDir, "output.docx");

            // Convert and upload PDF
            String pdfKey = null;
            try (XWPFDocument docForPdf = new XWPFDocument(new ByteArrayInputStream(docxBytes));
                 ByteArrayOutputStream pdfOut = new ByteArrayOutputStream()) {
                PdfConverter.getInstance().convert(docForPdf, pdfOut, PdfOptions.create());
                pdfKey = fileStorageService.store(
                        new ByteArrayInputStream(pdfOut.toByteArray()), subDir, "output.pdf");
            } catch (Exception e) {
                log.warn("PDF conversion failed for {}, continuing without PDF", docId, e);
            }

            // Persist record
            GeneratedDocument genDoc = GeneratedDocument.builder()
                    .formTemplate(template)
                    .generatedBy(getCurrentUserId())
                    .docxFilePath(docxKey)
                    .pdfFilePath(pdfKey)
                    .generatedFileName("output_" + docId + ".docx")
                    .originalTemplateName(template.getOriginalFileName())
                    .fileSize((long) docxBytes.length)
                    .build();
            genDoc = generatedDocumentRepository.save(genDoc);

            // Presigned URLs (15-minute validity)
            String docxUrl = fileStorageService.getPresignedUrl(docxKey, 15);
            String pdfUrl = pdfKey != null ? fileStorageService.getPresignedUrl(pdfKey, 15) : null;

            return DocumentGenerateResponse.builder()
                    .generatedDocumentId(genDoc.getId())
                    .docxPresignedUrl(docxUrl)
                    .pdfPresignedUrl(pdfUrl)
                    .build();

        } catch (AppException ae) {
            throw ae;
        } catch (Exception e) {
            log.error("generateDocumentV2 failed for template {}", templateId, e);
            throw new AppException(ErrorCode.DOCUMENT_GENERATION_FAILED);
        }
    }

    private void applyTextFieldToDoc(XWPFDocument doc, TemplateField field, Map<String, Object> data) {
        Object value = lookupValue(data, field.getFieldKey());
        String strValue = value != null ? value.toString() : "";

        List<XWPFParagraph> paragraphs = doc.getParagraphs();
        if (field.getParagraphIndex() < 0 || field.getParagraphIndex() >= paragraphs.size()) return;

        XWPFParagraph paragraph = paragraphs.get(field.getParagraphIndex());
        List<XWPFRun> runs = paragraph.getRuns();
        if (runs.isEmpty()) {
            XWPFRun newRun = paragraph.createRun();
            newRun.setText(strValue);
            return;
        }

        int rIdx = Math.min(Math.max(0, field.getRunIndex()), runs.size() - 1);
        XWPFRun originalRun = runs.get(rIdx);
        String fullText = originalRun.text();
        if (fullText == null || fullText.isEmpty()) fullText = originalRun.toString();
        if (fullText == null) fullText = "";

        CTRPr rPr = originalRun.getCTR().isSetRPr()
                ? (CTRPr) originalRun.getCTR().getRPr().copy()
                : null;

        int insertAt = paragraph.getRuns().indexOf(originalRun);
        if (insertAt < 0) insertAt = 0;
        paragraph.removeRun(insertAt);

        int startOff = field.getStartOffset();
        int endOff = field.getEndOffset() > 0 ? field.getEndOffset() : fullText.length();


        int safeStart = Math.min(Math.max(0, startOff), fullText.length());
        int safeEnd = Math.min(Math.max(safeStart, endOff), fullText.length());

        String trimmed = fullText.trim();
        boolean isPureDotLine = !trimmed.isEmpty() && trimmed.matches("^[\\.\\_\\s]+$");

        if (isPureDotLine) {
            safeStart = 0;
            safeEnd = fullText.length();
        } else if (safeStart == 0 && (safeEnd == 0 || safeEnd >= fullText.length() || fullText.substring(safeStart).contains("."))) {
            safeEnd = fullText.length();
        } else {
            int firstDot = findFirstDotOrUnderscore(fullText);
            if (firstDot >= 0 && startOff >= firstDot) {
                safeStart = firstDot;
                safeEnd = fullText.length();
            } else if (firstDot >= 0 && startOff < firstDot && endOff >= firstDot) {
                safeEnd = fullText.length();
            }
        }

        if (safeStart > 0) {
            XWPFRun before = paragraph.insertNewRun(insertAt++);
            before.setText(fullText.substring(0, safeStart));
            if (rPr != null) before.getCTR().setRPr((CTRPr) rPr.copy());
        }

        XWPFRun valueRun = paragraph.insertNewRun(insertAt++);
        valueRun.setText(strValue);
        if (rPr != null) valueRun.getCTR().setRPr((CTRPr) rPr.copy());

        if (safeEnd < fullText.length()) {
            XWPFRun after = paragraph.insertNewRun(insertAt++);
            after.setText(fullText.substring(safeEnd));
            if (rPr != null) after.getCTR().setRPr((CTRPr) rPr.copy());
        }

        cleanSubsequentDotRuns(paragraph, insertAt);
    }

    private void cleanSubsequentDotRuns(XWPFParagraph paragraph, int startIndex) {
        List<XWPFRun> runs = paragraph.getRuns();
        for (int i = runs.size() - 1; i >= startIndex; i--) {
            XWPFRun run = runs.get(i);
            String txt = run.text();
            if (txt == null || txt.isEmpty()) txt = run.toString();
            if (txt != null) {
                String trimmed = txt.trim();
                if (!trimmed.isEmpty() && trimmed.matches("^[\\.\\_\\s]+$")) {
                    paragraph.removeRun(i);
                }
            }
        }
    }

    private Object lookupValue(Map<String, Object> data, String key) {
        if (data == null || key == null) return null;
        if (data.containsKey(key)) return data.get(key);

        for (Map.Entry<String, Object> entry : data.entrySet()) {
            if (entry.getKey().equalsIgnoreCase(key)) return entry.getValue();
            String norm1 = entry.getKey().toLowerCase().replaceAll("[^a-z0-9]", "");
            String norm2 = key.toLowerCase().replaceAll("[^a-z0-9]", "");
            if (!norm1.isEmpty() && norm1.equals(norm2)) return entry.getValue();
        }
        return null;
    }

    private int findFirstDotOrUnderscore(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == '.' || c == '_') return i;
        }
        return -1;
    }




    @SuppressWarnings("unchecked")
    private void applyTableFieldToDoc(XWPFDocument doc, TemplateField field, Map<String, Object> data) {
        if (field.getTableIndex() == null || field.getTableRowIndex() == null) return;
        Object value = data.get(field.getFieldKey());
        if (!(value instanceof List)) return;

        List<Map<String, Object>> rows;
        try {
            rows = objectMapper.convertValue(value, new TypeReference<>() {});
        } catch (Exception e) {
            return;
        }

        List<String> colKeys = new ArrayList<>();
        if (field.getTableColumns() != null) {
            try {
                List<Map<String, Object>> cols = objectMapper.readValue(
                        field.getTableColumns(), new TypeReference<>() {});
                cols.forEach(c -> colKeys.add((String) c.get("key")));
            } catch (Exception e) {
                log.warn("Failed to parse tableColumns for field {}", field.getFieldKey());
            }
        }

        List<XWPFTable> tables = doc.getTables();
        if (field.getTableIndex() >= tables.size()) return;
        XWPFTable table = tables.get(field.getTableIndex());
        XWPFTableRow sampleRow = table.getRow(field.getTableRowIndex());
        if (sampleRow == null) return;

        for (Map<String, Object> rowData : rows) {
            XWPFTableRow newRow = table.createRow();
            List<XWPFTableCell> newCells = newRow.getTableCells();
            List<XWPFTableCell> sampleCells = sampleRow.getTableCells();
            for (int ci = 0; ci < newCells.size(); ci++) {
                XWPFTableCell newCell = newCells.get(ci);
                if (ci < sampleCells.size() && sampleCells.get(ci).getCTTc().isSetTcPr()) {
                    newCell.getCTTc().setTcPr((CTTcPr) sampleCells.get(ci).getCTTc().getTcPr().copy());
                }
                String key = ci < colKeys.size() ? colKeys.get(ci) : String.valueOf(ci);
                Object cellVal = rowData.get(key);
                newCell.setText(cellVal != null ? cellVal.toString() : "");
            }
        }
        table.removeRow(field.getTableRowIndex());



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
