package fit.iuh.service.form.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import fit.iuh.configuration.StorageProperties;
import fit.iuh.dto.request.form.DocumentGenerateRequest;
import fit.iuh.entity.*;
import fit.iuh.exception.AppException;
import fit.iuh.exception.ErrorCode;
import fit.iuh.repository.form.FormDataRepository;
import fit.iuh.repository.form.FormFieldRepository;
import fit.iuh.repository.form.FormTemplateRepository;
import fit.iuh.repository.form.GeneratedDocumentRepository;
import fit.iuh.repository.innovation.InnovationRepository;
import fit.iuh.service.form.DocumentGenerationService;
import fit.iuh.service.storage.FileStorageService;
import fit.iuh.util.DocxGenerator;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.Resource;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.file.Path;
import java.util.HashMap;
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
    fit.iuh.repository.user.UserRepository userRepository;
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
            fit.iuh.entity.User user = null;
            if (userId != null) {
                user = userRepository.findByPersonalId(userId).orElse(null);
            }

            innovation = Innovation.builder()
                    .innovationName("Sáng kiến: " + template.getName())
                    .status(fit.iuh.entity.enums.InnovationStatus.DRAFT)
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
        Map<String, fit.iuh.entity.FormField> fieldMapping = new HashMap<>();
        
        for (FormField field : template.getFields()) {
            fieldMapping.put(field.getPlaceholder() != null ? field.getPlaceholder().replaceAll("[\\{\\[\\}\\]]", "") : field.getFieldKey(), field);
            
            Object value = request.getFormData().get(field.getFieldKey());
            if (field.getRequired() && (value == null || value.toString().trim().isEmpty())) {
                throw new AppException(ErrorCode.TEMPLATE_FIELD_REQUIRED); // Or a specific error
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
            // Load template resource
            Resource templateResource = fileStorageService.loadAsResource(template.getTemplateFilePath());

            // Define output path: generated/{innovationId}/{uuid}.docx
            String outputFileName = UUID.randomUUID().toString() + ".docx";
            String subDir = storageProperties.getGeneratedDir() + "/" + innovation.getId();
            Path targetDir = fileStorageService.getFullPath(subDir);
            targetDir.toFile().mkdirs();
            Path targetPath = targetDir.resolve(outputFileName);

            // Generate DOCX
            try (FileOutputStream fos = new FileOutputStream(targetPath.toFile())) {
                DocxGenerator.generate(templateResource.getInputStream(), fos, request.getFormData(), fieldMapping);
            }

            // Save GeneratedDocument entity
            String relativePath = storageProperties.getBasePath() + "/" + subDir + "/" + outputFileName;
            // The fileStorageService usually returns a path relative to the base directory. Let's manually construct it.
            String storedRelativePath = subDir + "/" + outputFileName;

            GeneratedDocument genDoc = GeneratedDocument.builder()
                    .innovation(innovation)
                    .formTemplate(template)
                    .generatedBy(getCurrentUserId())
                    .docxFilePath(storedRelativePath)
                    .generatedFileName("BieuMau_" + innovation.getId() + ".docx")
                    .originalTemplateName(template.getOriginalFileName())
                    .fileSize(targetPath.toFile().length())
                    .build();
                    
            genDoc = generatedDocumentRepository.save(genDoc);
            
            log.info("Document generated successfully: {}", storedRelativePath);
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
