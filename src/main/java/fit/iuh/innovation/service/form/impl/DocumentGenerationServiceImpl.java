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
    fit.iuh.innovation.repository.form.GeneratedDocumentRepository generatedDocumentRepository;
    fit.iuh.shared.service.storage.FileStorageService fileStorageService;

    /** Roles that may read every innovation's documents (faculty, councils, administrators); authors read their own. */
    static final java.util.Set<String> READERS = java.util.Set.of(fit.iuh.shared.constant.PredefinedRole.ADMIN_ROLE, fit.iuh.shared.constant.PredefinedRole.QUAN_TRI_VIEN_KHOA,
            fit.iuh.shared.constant.PredefinedRole.TRUONG_KHOA, fit.iuh.shared.constant.PredefinedRole.TV_HOI_DONG, fit.iuh.shared.constant.PredefinedRole.THU_KY, fit.iuh.shared.constant.PredefinedRole.QUAN_TRI_VIEN_QLKH_HTQT,
            fit.iuh.shared.constant.PredefinedRole.TV_HOI_DONG_TRUONG, fit.iuh.shared.constant.PredefinedRole.CHU_TICH_HD_TRUONG, fit.iuh.shared.constant.PredefinedRole.QUAN_TRI_VIEN_HE_THONG);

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
        // editable (draft or submitted) until the round leaves its submission phase (scoring starts)
        if (innovation.getStatus() != InnovationStatus.DRAFT && innovation.getStatus() != InnovationStatus.SUBMITTED)
            throw new AppException(ErrorCode.INVALID_INNOVATION_STATUS);
        InnovationSchedule.requireSubmission(innovation.getInnovationRound(), InnovationSchedule.today());
        fit.iuh.innovation.service.form.marker.TemplateEngines.requireV3(version);
        if (!java.util.Objects.equals(innovation.getCreatedBy(), currentUser())) throw new AppException(ErrorCode.UNAUTHORIZED);
        var generated = markerDocumentService.generate(template.getId(), version.getId(), request.getFormData(), "blank", innovation);
        // filling the same form again replaces the previous file of this innovation
        for (var old : generatedDocumentRepository.findByInnovationId(innovation.getId())) {
            if (old.getId().equals(generated.getId()) || old.getFormTemplate() == null || !old.getFormTemplate().getId().equals(template.getId())) continue;
            generatedDocumentRepository.delete(old);
            for (String key : new String[]{old.getDocxFilePath(), old.getPdfFilePath()}) {
                if (key == null) continue;
                try { fileStorageService.delete(key); } catch (RuntimeException e) { log.warn("Could not delete replaced document {}", key, e); }
            }
        }
        return generated.getId();
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.List<fit.iuh.innovation.dto.response.form.InnovationDocumentResponse> listForInnovation(String innovationId) {
        Innovation innovation = innovationRepository.findById(innovationId)
                .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_FOUND));
        if (!java.util.Objects.equals(innovation.getCreatedBy(), currentUser()) && !isReader()) throw new AppException(ErrorCode.UNAUTHORIZED);
        return generatedDocumentRepository.findByInnovationId(innovationId).stream()
                .map(d -> new fit.iuh.innovation.dto.response.form.InnovationDocumentResponse(d.getId(), d.getGeneratedFileName(),
                        d.getFormTemplate() == null ? null : d.getFormTemplate().getId(),
                        d.getFormTemplate() == null ? null : d.getFormTemplate().getTemplateType(), d.getCreatedAt()))
                .sorted(java.util.Comparator.comparing(d -> d.templateType() == null ? "" : d.templateType()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public GeneratedDocument readable(String documentId) {
        GeneratedDocument doc = generatedDocumentRepository.findById(documentId)
                .orElseThrow(() -> new AppException(ErrorCode.DOCUMENT_NOT_FOUND));
        String user = currentUser();
        boolean author = doc.getInnovation() != null && java.util.Objects.equals(doc.getInnovation().getCreatedBy(), user);
        if (!author && !java.util.Objects.equals(doc.getGeneratedBy(), user) && !isReader()) throw new AppException(ErrorCode.UNAUTHORIZED);
        return doc;
    }

    private static String currentUser() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? null : auth.getName();
    }

    private static boolean isReader() {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> READERS.contains(a.getAuthority().replaceFirst("^ROLE_", "")));
    }
}
