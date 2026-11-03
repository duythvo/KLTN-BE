package fit.iuh.innovation.service.form.impl;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.shared.entity.User;

import tools.jackson.databind.ObjectMapper;
import fit.iuh.shared.configuration.StorageProperties;
import fit.iuh.innovation.dto.request.form.DocumentGenerateRequest;
import fit.iuh.innovation.entity.*;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.innovation.repository.form.FormDataRepository;
import fit.iuh.innovation.repository.form.FormFieldRepository;
import fit.iuh.innovation.repository.form.FormTemplateRepository;
import fit.iuh.innovation.repository.form.GeneratedDocumentRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.form.DocumentGenerationService;
import fit.iuh.shared.service.storage.FileStorageService;
import fit.iuh.innovation.util.DocxGenerator;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;


/**
 * Service implementation for document generation.
 */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class DocumentGenerationServiceImpl implements DocumentGenerationService {

    InnovationRepository innovationRepository;
    FormTemplateRepository formTemplateRepository;
    FormFieldRepository formFieldRepository;
    FormDataRepository formDataRepository;
    GeneratedDocumentRepository generatedDocumentRepository;
    fit.iuh.innovation.repository.form.TemplateVersionRepository templateVersionRepository;
    fit.iuh.innovation.repository.form.TemplateFieldRepository templateFieldRepository;
    fit.iuh.innovation.service.form.TemplateFieldService templateFieldService;
    fit.iuh.shared.repository.user.UserRepository userRepository;
    FileStorageService fileStorageService;
    StorageProperties storageProperties;
    ObjectMapper objectMapper;

    @Override
    @Transactional
    public String generateDocument(DocumentGenerateRequest request) {
        Innovation innovation = innovationRepository.findById(request.getInnovationId())
                .orElse(null);

        FormTemplate template = formTemplateRepository.findById(request.getFormTemplateId())
                .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_NOT_FOUND));

        if (innovation == null) {
            String userId = getCurrentUserId();
            fit.iuh.shared.entity.User user = null;
            if (userId != null) {
                user = userRepository.findByPersonalId(userId).orElse(null);
            }

            innovation = Innovation.builder()
                    .innovationName("Sáng kiến: " + template.getName())
                    .status(fit.iuh.innovation.entity.enums.InnovationStatus.DRAFT)
                    .innovationRound(template.getInnovationRound())
                    .createdBy(userId)
                    .user(user)
                    .build();
            innovation = innovationRepository.save(innovation);
        }

        if (template.getTemplateFilePath() == null) {
            throw new AppException(ErrorCode.TEMPLATE_NOT_FOUND);
        }

        // Validate required fields and map original raw placeholder keys to the configured fieldKey
        Map<String, fit.iuh.innovation.entity.FormField> fieldMapping = new HashMap<>();
        
        for (FormField field : template.getFields()) {
            fieldMapping.put(field.getPlaceholder() != null ? field.getPlaceholder().replaceAll("[\\{\\[\\}\\]]", "") : field.getFieldKey(), field);
            
            Object value = request.getFormData().get(field.getFieldKey());
            if (Boolean.TRUE.equals(field.getRequired()) && (value == null || value.toString().trim().isEmpty())) {
                throw new AppException(ErrorCode.TEMPLATE_FIELD_REQUIRED);
            }

            // Save FormData to DB
            FormData formData = FormData.builder()
                    .innovation(innovation)
                    .formTemplate(template)
                    .formField(field)
                    .value(objectMapper.valueToTree(value))
                    .build();
            formDataRepository.save(formData);
        }

        try {
            Resource templateResource = fileStorageService.loadAsResource(template.getTemplateFilePath());

            String outputFileName = UUID.randomUUID().toString() + ".docx";
            String subDir = storageProperties.getGeneratedDir() + "/" + innovation.getId();

            ByteArrayOutputStream docxOut = new ByteArrayOutputStream();

            // Check for run-level TemplateFields
            TemplateVersion version = templateVersionRepository
                    .findTopByFormTemplateIdOrderByVersionNumberDesc(template.getId())
                    .orElse(null);

            List<TemplateField> runFields = version != null
                    ? templateFieldRepository.findByTemplateVersionIdOrderByParagraphIndexAscRunIndexAscStartOffsetAsc(version.getId())
                    : List.of();

            try (org.apache.poi.xwpf.usermodel.XWPFDocument doc = new org.apache.poi.xwpf.usermodel.XWPFDocument(templateResource.getInputStream())) {
                if (!runFields.isEmpty()) {
                    DocxGenerator.applyFieldsToDoc(doc, runFields, request.getFormData(), fileStorageService);
                }
                DocxGenerator.processDocument(doc, request.getFormData(), fieldMapping, fileStorageService);
                doc.write(docxOut);
            }


            byte[] docxBytes = docxOut.toByteArray();


            // Upload to storage (MinIO or local)
            String storedRelativePath = fileStorageService.store(
                    new java.io.ByteArrayInputStream(docxBytes), subDir, outputFileName);

            GeneratedDocument genDoc = GeneratedDocument.builder()
                    .innovation(innovation)
                    .formTemplate(template)
                    .generatedBy(getCurrentUserId())
                    .docxFilePath(storedRelativePath)
                    .generatedFileName("BieuMau_" + innovation.getId() + ".docx")
                    .originalTemplateName(template.getOriginalFileName())
                    .fileSize((long) docxBytes.length)
                    .build();

            genDoc = generatedDocumentRepository.save(genDoc);
            log.info("Document generated: {}", storedRelativePath);
            return genDoc.getId();

        } catch (Exception e) {
            log.error("Failed to generate document for innovation {}", innovation.getId(), e);
            throw new AppException(ErrorCode.DOCUMENT_GENERATION_FAILED);
        }

    }

    private String getCurrentUserId() {
        try {
            return SecurityContextHolder.getContext().getAuthentication().getName();
        } catch (Exception e) {
            return null;
        }
    }
}
