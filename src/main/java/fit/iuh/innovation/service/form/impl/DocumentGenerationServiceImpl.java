package fit.iuh.innovation.service.form.impl;
import fit.iuh.innovation.entity.enums.InnovationStatus;

import fit.iuh.innovation.dto.request.form.DocumentGenerateRequest;
import fit.iuh.innovation.entity.*;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.innovation.repository.form.FormTemplateRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.form.DocumentGenerationService;
import fit.iuh.innovation.service.innovation.InnovationSchedule;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Generates an innovation's document from a v3 template (MarkerDocumentService fills the Word content controls).
 */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class DocumentGenerationServiceImpl implements DocumentGenerationService {

    InnovationRepository innovationRepository;
    FormTemplateRepository formTemplateRepository;
    fit.iuh.innovation.repository.form.TemplateVersionRepository templateVersionRepository;
    fit.iuh.innovation.service.form.marker.MarkerDocumentService markerDocumentService;

    @Override
    @Transactional
    public String generateDocument(DocumentGenerateRequest request) {
        Innovation innovation = innovationRepository.findById(request.getInnovationId())
                .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_FOUND));

        FormTemplate template = formTemplateRepository.findById(request.getFormTemplateId())
                .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_NOT_FOUND));
        TemplateVersion version = templateVersionRepository.findTopByFormTemplateIdOrderByVersionNumberDesc(template.getId()).orElse(null);
        if (request.getTemplateVersionId() != null) {
            version = templateVersionRepository.findById(request.getTemplateVersionId())
                    .filter(v -> v.getFormTemplate().getId().equals(template.getId()))
                    .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_VERSION_NOT_FOUND));
        }

        if (innovation.getInnovationRound() == null) throw new AppException(ErrorCode.INNOVATION_ROUND_REQUIRED);
        if (template.getInnovationRound() != null
                && !template.getInnovationRound().getId().equals(innovation.getInnovationRound().getId())) {
            throw new AppException(ErrorCode.INVALID_INNOVATION_ROUND);
        }
        if (innovation.getStatus() != fit.iuh.innovation.entity.enums.InnovationStatus.DRAFT) throw new AppException(ErrorCode.INVALID_INNOVATION_STATUS);
        InnovationSchedule.requireSubmission(innovation.getInnovationRound(), InnovationSchedule.today());
        fit.iuh.innovation.service.form.marker.TemplateEngines.requireV3(version);
        return markerDocumentService.generate(template.getId(), version.getId(), request.getFormData(), "blank", innovation).getId();
    }
}
