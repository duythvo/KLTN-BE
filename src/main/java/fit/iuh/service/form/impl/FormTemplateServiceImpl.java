package fit.iuh.service.form.impl;

import fit.iuh.configuration.StorageProperties;
import fit.iuh.dto.request.form.FormFieldConfigRequest;
import fit.iuh.dto.response.form.*;
import fit.iuh.entity.*;
import fit.iuh.entity.enums.TemplateStatus;
import fit.iuh.exception.AppException;
import fit.iuh.exception.ErrorCode;
import fit.iuh.repository.form.*;
import fit.iuh.repository.innovation.InnovationRoundRepository;
import fit.iuh.service.form.FormTemplateService;
import fit.iuh.service.storage.FileStorageService;
import fit.iuh.util.DocxPlaceholderScanner;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Implementation of {@link FormTemplateService}.
 * Handles the full lifecycle of document templates: upload → scan → configure → activate.
 */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class FormTemplateServiceImpl implements FormTemplateService {

    FormTemplateRepository formTemplateRepository;
    FormFieldRepository formFieldRepository;
    InnovationRoundRepository innovationRoundRepository;
    TemplateVersionRepository templateVersionRepository;
    TemplateFieldRepository templateFieldRepository;
    GeneratedDocumentRepository generatedDocumentRepository;
    FormDataRepository formDataRepository;
    FileStorageService fileStorageService;
    StorageProperties storageProperties;

    // ── Upload & Scan ──────────────────────────────────────────────────────────

    @Override
    @Transactional
    public FormTemplateUploadResponse uploadTemplate(String innovationRoundId, String name, MultipartFile file) {
        return uploadTemplate(innovationRoundId, name, null, null, file);
    }

    @Override
    @Transactional
    public FormTemplateUploadResponse uploadTemplate(String innovationRoundId, String name, String templateType, String targetAudience, MultipartFile file) {
        // Validate file type
        String originalFileName = file.getOriginalFilename();
        if (originalFileName == null || !originalFileName.toLowerCase().endsWith(".docx")) {
            throw new AppException(ErrorCode.TEMPLATE_INVALID_FILE);
        }

        InnovationRound round = null;
        boolean isLibrary = false;

        if (innovationRoundId != null && !innovationRoundId.trim().isEmpty() && !"library".equalsIgnoreCase(innovationRoundId.trim())) {
            round = innovationRoundRepository.findById(innovationRoundId)
                    .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_ROUND_NOT_FOUND));
        } else {
            isLibrary = true;
        }

        // Create the template entity first (to get ID for storage path)
        FormTemplate template = FormTemplate.builder()
                .name(name)
                .templateType(templateType)
                .targetAudience(targetAudience)
                .isLibraryTemplate(isLibrary)
                .originalFileName(originalFileName)
                .status(TemplateStatus.DRAFT)
                .innovationRound(round)
                .createdBy(getCurrentUserId())
                .build();
        template = formTemplateRepository.save(template);

        // Store the file:
        // Round template: templates/{roundId}/{templateId}/template.docx
        // Library template: templates/library/{templateId}/template.docx
        String folder = (round != null) ? round.getId() : "library";
        String subDir = storageProperties.getTemplatesDir() + "/" + folder + "/" + template.getId();
        String relativePath = fileStorageService.store(file, subDir, "template.docx");
        template.setTemplateFilePath(relativePath);
        formTemplateRepository.save(template);

        // Create TemplateVersion record for immutable versioning
        createNewVersion(template.getId(), relativePath, getCurrentUserId());

        List<PlaceholderInfoResponse> placeholders = scanFile(file);

        log.info("Template uploaded: id={}, name={}, type={}, audience={}, placeholders={}",
                template.getId(), name, templateType, targetAudience, placeholders.size());

        return FormTemplateUploadResponse.builder()
                .id(template.getId())
                .name(template.getName())
                .originalFileName(originalFileName)
                .status(template.getStatus())
                .placeholders(placeholders)
                .build();
    }

    // ── Field Configuration ────────────────────────────────────────────────────

    @Override
    @Transactional
    public FormTemplateDetailResponse configureFields(String templateId, List<FormFieldConfigRequest> fieldRequests) {
        FormTemplate template = findTemplateOrThrow(templateId);

        // Clear existing fields but keep the collection reference for Hibernate orphanRemoval
        template.getFields().clear();

        for (int i = 0; i < fieldRequests.size(); i++) {
            FormFieldConfigRequest req = fieldRequests.get(i);
            FormField field = FormField.builder()
                    .fieldKey(req.getFieldKey())
                    .label(req.getLabel())
                    .fieldType(req.getFieldType())
                    .required(req.getRequired() != null ? req.getRequired() : false)
                    .orderIndex(req.getOrderIndex() != null ? req.getOrderIndex() : i)
                    .placeholder(req.getPlaceholder())
                    .description(req.getDescription())
                    .defaultValue(req.getDefaultValue())
                    .options(req.getOptions())
                    .tableColumns(req.getTableColumns())
                    .formTemplate(template)
                    .build();
            template.getFields().add(field);
        }

        template.setUpdatedBy(getCurrentUserId());
        template = formTemplateRepository.save(template);

        log.info("Fields configured for template {}: {} fields", templateId, template.getFields().size());
        return toDetailResponse(template);
    }

    // ── Lifecycle ──────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public void activateTemplate(String templateId) {
        FormTemplate template = findTemplateOrThrow(templateId);

        if (template.getStatus() == TemplateStatus.ACTIVE) {
            throw new AppException(ErrorCode.TEMPLATE_ALREADY_ACTIVE);
        }

        // Validate that fields have been configured (either FormField or TemplateField)
        boolean hasOldFields = template.getFields() != null && !template.getFields().isEmpty();
        boolean hasNewFields = templateVersionRepository
                .findTopByFormTemplateIdOrderByVersionNumberDesc(templateId)
                .map(version -> !templateFieldRepository
                        .findByTemplateVersionIdOrderByParagraphIndexAscRunIndexAscStartOffsetAsc(version.getId())
                        .isEmpty())
                .orElse(false);

        if (!hasOldFields && !hasNewFields) {
            throw new AppException(ErrorCode.TEMPLATE_FIELD_NOT_FOUND);
        }

        template.setStatus(TemplateStatus.ACTIVE);
        template.setUpdatedBy(getCurrentUserId());
        formTemplateRepository.save(template);

        log.info("Template activated: {}", templateId);
    }


    // ── Queries ────────────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public FormTemplateDetailResponse getTemplateDetail(String templateId) {
        FormTemplate template = findTemplateOrThrow(templateId);
        return toDetailResponse(template);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FormTemplateListResponse> getTemplatesByRound(String innovationRoundId) {
        // Validate round exists
        if (!innovationRoundRepository.existsById(innovationRoundId)) {
            throw new AppException(ErrorCode.INNOVATION_ROUND_NOT_FOUND);
        }

        return formTemplateRepository.findByInnovationRoundId(innovationRoundId)
                .stream()
                .map(this::toListResponse)
                .collect(Collectors.toList());
    }

    // ── Delete ─────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public void deleteTemplate(String templateId) {
        FormTemplate template = findTemplateOrThrow(templateId);

        // 1. Clean up generated documents referencing this template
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

        formTemplateRepository.delete(template);
        log.info("Template deleted cleanly: {}", templateId);
    }

    // ── Rescan ─────────────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public List<PlaceholderInfoResponse> rescanPlaceholders(String templateId) {
        FormTemplate template = findTemplateOrThrow(templateId);

        if (template.getTemplateFilePath() == null) {
            throw new AppException(ErrorCode.TEMPLATE_NOT_FOUND);
        }

        try {
            var resource = fileStorageService.loadAsResource(template.getTemplateFilePath());
            var placeholders = DocxPlaceholderScanner.scan(resource.getInputStream());
            return placeholders.stream()
                    .map(p -> PlaceholderInfoResponse.builder()
                            .rawPlaceholder(p.getRawPlaceholder())
                            .cleanKey(p.getCleanKey())
                            .suggestedFieldKey(p.getSuggestedFieldKey())
                            .syntax(p.getSyntax())
                            .contextType(p.getContextType())
                            .build())
                    .collect(Collectors.toList());
        } catch (IOException e) {
            log.error("Failed to rescan template: {}", templateId, e);
            throw new AppException(ErrorCode.TEMPLATE_NOT_FOUND);
        }
    }

    // ── Private helpers ────────────────────────────────────────────────────────

    private FormTemplate findTemplateOrThrow(String templateId) {
        return formTemplateRepository.findById(templateId)
                .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_NOT_FOUND));
    }

    private List<PlaceholderInfoResponse> scanFile(MultipartFile file) {
        try {
            var placeholders = DocxPlaceholderScanner.scan(file.getInputStream());

            return placeholders.stream()
                    .map(p -> PlaceholderInfoResponse.builder()
                            .rawPlaceholder(p.getRawPlaceholder())
                            .cleanKey(p.getCleanKey())
                            .suggestedFieldKey(p.getSuggestedFieldKey())
                            .syntax(p.getSyntax())
                            .contextType(p.getContextType())
                            .build())
                    .collect(Collectors.toList());
        } catch (IOException e) {
            log.error("Failed to scan template for placeholders", e);
            throw new AppException(ErrorCode.TEMPLATE_FILE_UPLOAD_FAILED);
        }
    }

    private FormTemplateDetailResponse toDetailResponse(FormTemplate template) {
        List<FormFieldResponse> fieldResponses = template.getFields().stream()
                .sorted(Comparator.comparingInt(f -> f.getOrderIndex() != null ? f.getOrderIndex() : 0))
                .map(this::toFieldResponse)
                .collect(Collectors.toList());

        return FormTemplateDetailResponse.builder()
                .id(template.getId())
                .name(template.getName())
                .description(template.getDescription())
                .originalFileName(template.getOriginalFileName())
                .status(template.getStatus())
                .templateType(template.getTemplateType())
                .targetAudience(template.getTargetAudience())
                .isLibraryTemplate(template.getIsLibraryTemplate() != null ? template.getIsLibraryTemplate() : false)
                .innovationRoundId(template.getInnovationRound() != null ? template.getInnovationRound().getId() : null)
                .innovationRoundName(template.getInnovationRound() != null ? template.getInnovationRound().getName() : null)
                .createdAt(template.getCreatedAt())
                .updatedAt(template.getUpdatedAt())
                .createdBy(template.getCreatedBy())
                .fields(fieldResponses)
                .build();
    }

    private FormTemplateListResponse toListResponse(FormTemplate template) {
        return FormTemplateListResponse.builder()
                .id(template.getId())
                .name(template.getName())
                .description(template.getDescription())
                .originalFileName(template.getOriginalFileName())
                .status(template.getStatus())
                .templateType(template.getTemplateType())
                .targetAudience(template.getTargetAudience())
                .isLibraryTemplate(template.getIsLibraryTemplate() != null ? template.getIsLibraryTemplate() : false)
                .fieldCount(template.getFields() != null ? template.getFields().size() : 0)
                .createdAt(template.getCreatedAt())
                .createdBy(template.getCreatedBy())
                .build();
    }

    @Override
    @Transactional
    public FormTemplateDetailResponse toggleLibraryTemplate(String templateId, boolean isLibrary) {
        FormTemplate template = findTemplateOrThrow(templateId);
        template.setIsLibraryTemplate(isLibrary);
        template = formTemplateRepository.save(template);
        log.info("Toggled library flag for template {}: {}", templateId, isLibrary);
        return toDetailResponse(template);
    }

    @Override
    @Transactional(readOnly = true)
    public List<FormTemplateListResponse> getLibraryTemplates() {
        return formTemplateRepository.findByIsLibraryTemplateTrue().stream()
                .map(this::toListResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public FormTemplateDetailResponse cloneTemplateToRound(String templateId, String targetRoundId) {
        FormTemplate source = findTemplateOrThrow(templateId);
        InnovationRound targetRound = null;
        boolean isLibrary = false;

        if (targetRoundId != null && !targetRoundId.trim().isEmpty() && !"library".equalsIgnoreCase(targetRoundId.trim())) {
            targetRound = innovationRoundRepository.findById(targetRoundId)
                    .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_ROUND_NOT_FOUND));
        } else {
            isLibrary = true;
        }

        String userId = getCurrentUserId();
        String newName = source.getName();
        if (targetRound == null) {
            newName = source.getName().contains("(Bản sao)") ? source.getName() : source.getName() + " (Bản sao)";
        }

        FormTemplate cloned = FormTemplate.builder()
                .name(newName)
                .description(source.getDescription())
                .templateType(source.getTemplateType())
                .targetAudience(source.getTargetAudience())
                .originalFileName(source.getOriginalFileName())
                .status(TemplateStatus.DRAFT)
                .innovationRound(targetRound)
                .isLibraryTemplate(isLibrary)
                .createdBy(userId)
                .build();
        cloned = formTemplateRepository.save(cloned);

        // Copy file in storage
        if (source.getTemplateFilePath() != null) {
            try {
                org.springframework.core.io.Resource srcRes = fileStorageService.loadAsResource(source.getTemplateFilePath());
                String folder = (targetRound != null) ? targetRound.getId() : "library";
                String subDir = storageProperties.getTemplatesDir() + "/" + folder + "/" + cloned.getId();
                String newPath = fileStorageService.store(srcRes.getInputStream(), subDir, "template.docx");
                cloned.setTemplateFilePath(newPath);
                formTemplateRepository.save(cloned);

                // Create new version
                TemplateVersion newVersion = createNewVersion(cloned.getId(), newPath, userId);

                // Clone run-level fields
                TemplateVersion sourceVersion = templateVersionRepository
                        .findTopByFormTemplateIdOrderByVersionNumberDesc(source.getId())
                        .orElse(null);
                if (sourceVersion != null) {
                    List<TemplateField> sourceFields = templateFieldRepository
                            .findByTemplateVersionIdOrderByParagraphIndexAscRunIndexAscStartOffsetAsc(sourceVersion.getId());
                    for (TemplateField sf : sourceFields) {
                        TemplateField cf = TemplateField.builder()
                                .templateVersion(newVersion)
                                .fieldKey(sf.getFieldKey())
                                .label(sf.getLabel())
                                .dataType(sf.getDataType())
                                .paragraphIndex(sf.getParagraphIndex())
                                .runIndex(sf.getRunIndex())
                                .startOffset(sf.getStartOffset())
                                .endOffset(sf.getEndOffset())
                                .tableIndex(sf.getTableIndex())
                                .tableRowIndex(sf.getTableRowIndex())
                                .tableColumns(sf.getTableColumns())
                                .build();
                        templateFieldRepository.save(cf);
                    }
                }
            } catch (Exception e) {
                log.error("Failed to copy template file during clone: {}", e.getMessage(), e);
            }
        }

        // Clone FormField entities
        if (source.getFields() != null) {
            for (FormField sf : source.getFields()) {
                FormField cf = FormField.builder()
                        .formTemplate(cloned)
                        .fieldKey(sf.getFieldKey())
                        .label(sf.getLabel())
                        .fieldType(sf.getFieldType())
                        .required(sf.getRequired())
                        .orderIndex(sf.getOrderIndex())
                        .placeholder(sf.getPlaceholder())
                        .description(sf.getDescription())
                        .defaultValue(sf.getDefaultValue())
                        .options(sf.getOptions())
                        .tableColumns(sf.getTableColumns())
                        .build();
                formFieldRepository.save(cf);
            }
        }

        log.info("Cloned template {} to round {}: new template id={}", templateId, targetRoundId, cloned.getId());
        return toDetailResponse(formTemplateRepository.findById(cloned.getId()).orElse(cloned));
    }

    private FormFieldResponse toFieldResponse(FormField field) {
        return FormFieldResponse.builder()
                .id(field.getId())
                .fieldKey(field.getFieldKey())
                .label(field.getLabel())
                .fieldType(field.getFieldType())
                .required(field.getRequired())
                .orderIndex(field.getOrderIndex())
                .placeholder(field.getPlaceholder())
                .description(field.getDescription())
                .defaultValue(field.getDefaultValue())
                .options(field.getOptions())
                .tableColumns(field.getTableColumns())
                .build();
    }

    @Override
    @Transactional
    public List<PlaceholderInfoResponse> applyVisualEditor(String templateId, List<fit.iuh.dto.request.form.VisualReplacementRequest> requests) {
        FormTemplate template = findTemplateOrThrow(templateId);

        if (template.getTemplateFilePath() == null) {
            throw new AppException(ErrorCode.TEMPLATE_NOT_FOUND);
        }

        try {
            // Load template
            org.springframework.core.io.Resource resource = fileStorageService.loadAsResource(template.getTemplateFilePath());
            java.nio.file.Path tempFile = java.nio.file.Files.createTempFile("visual_editor_", ".docx");

            // Apply replacements and save to temp file
            try (java.io.FileOutputStream fos = new java.io.FileOutputStream(tempFile.toFile())) {
                fit.iuh.util.DocxVisualEditor.applyReplacements(resource.getInputStream(), fos, requests);
            }

            // Delete old file and store the new one
            fileStorageService.delete(template.getTemplateFilePath());
            String newPath;
            try (java.io.InputStream in = java.nio.file.Files.newInputStream(tempFile)) {
                newPath = fileStorageService.store(in, "templates", template.getOriginalFileName());
            }
            template.setTemplateFilePath(newPath);
            formTemplateRepository.save(template);

            // Rescan placeholders to register the new fields automatically
            return rescanPlaceholders(template.getId());

        } catch (Exception e) {
            log.error("Failed to apply visual editor replacements for template {}", templateId, e);
            throw new AppException(ErrorCode.TEMPLATE_FILE_UPLOAD_FAILED); // Reuse upload failed error
        }
    }

    private String getCurrentUserId() {
        try {
            return SecurityContextHolder.getContext().getAuthentication().getName();
        } catch (Exception e) {
            return null;
        }
    }

    @Override
    @Transactional
    public TemplateVersion createNewVersion(String templateId, String fileKey, String createdBy) {
        FormTemplate template = findTemplateOrThrow(templateId);
        int nextVersion = templateVersionRepository.countByFormTemplateId(templateId) + 1;
        TemplateVersion version = TemplateVersion.builder()
                .formTemplate(template)
                .versionNumber(nextVersion)
                .fileKey(fileKey)
                .createdBy(createdBy)
                .build();
        return templateVersionRepository.save(version);
    }
}
