package fit.iuh.innovation.service.form.impl;

import fit.iuh.innovation.dto.request.form.DocumentGenerateRequest;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.InnovationStatus;
import fit.iuh.innovation.repository.form.FormTemplateRepository;
import fit.iuh.innovation.repository.innovation.InnovationRepository;
import fit.iuh.innovation.service.form.DocumentGenerationService;
import fit.iuh.innovation.service.innovation.InnovationSchedule;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Generates an innovation's document from a v3 template (MarkerDocumentService fills the Word
 * content controls).
 */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class DocumentGenerationServiceImpl implements DocumentGenerationService {
    /** AI kiểm tra trùng (Phase 19): sửa biểu mẫu của sáng kiến đã nộp → kiểm tra lại. */
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    org.springframework.context.ApplicationEventPublisher events;

    /** Bài đã gán hội đồng (kể cả "không chấm điểm" vẫn SUBMITTED) thì không sửa hồ sơ nữa. */
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    fit.iuh.innovation.repository.council.CouncilInnovationRepository councilInnovations;

    InnovationRepository innovationRepository;
    fit.iuh.innovation.service.innovation.InnovationAccess innovationAccess;
    FormTemplateRepository formTemplateRepository;
    fit.iuh.innovation.repository.form.TemplateVersionRepository templateVersionRepository;
    fit.iuh.innovation.service.form.marker.MarkerDocumentService markerDocumentService;
    fit.iuh.innovation.repository.form.GeneratedDocumentRepository generatedDocumentRepository;
    fit.iuh.shared.service.storage.FileStorageService fileStorageService;
    fit.iuh.innovation.service.form.marker.FormAttachmentService formAttachments;
    tools.jackson.databind.ObjectMapper objectMapper;

    @Override
    @Transactional
    public String generateDocument(DocumentGenerateRequest request) {
        Innovation innovation =
                innovationRepository
                        .findById(request.getInnovationId())
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_FOUND));

        FormTemplate template =
                formTemplateRepository
                        .findById(request.getFormTemplateId())
                        .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_NOT_FOUND));
        TemplateVersion version =
                templateVersionRepository
                        .findTopByFormTemplateIdOrderByVersionNumberDesc(template.getId())
                        .orElse(null);
        if (request.getTemplateVersionId() != null) {
            version =
                    templateVersionRepository
                            .findById(request.getTemplateVersionId())
                            .filter(v -> v.getFormTemplate().getId().equals(template.getId()))
                            .orElseThrow(
                                    () -> new AppException(ErrorCode.TEMPLATE_VERSION_NOT_FOUND));
        }

        if (innovation.getInnovationRound() == null)
            throw new AppException(ErrorCode.INNOVATION_ROUND_REQUIRED);
        if (template.getInnovationRound() != null
                && !template.getInnovationRound()
                        .getId()
                        .equals(innovation.getInnovationRound().getId())) {
            throw new AppException(ErrorCode.INVALID_INNOVATION_ROUND);
        }
        // nộp rồi chỉ sửa được khi chưa vào hội đồng và còn trong hạn nộp (không tính nộp trễ)
        String authorDept =
                innovation.getUser() == null || innovation.getUser().getDepartment() == null
                        ? null
                        : innovation.getUser().getDepartment().getId();
        boolean submitted = innovation.getStatus() == InnovationStatus.SUBMITTED;
        if (innovation.getStatus() != InnovationStatus.DRAFT
                && !(submitted
                        && innovation.getInnovationRound() != null
                        && (councilInnovations == null
                                || !councilInnovations.existsByInnovation_Id(innovation.getId()))
                        && InnovationSchedule.beforeSubmissionDeadline(
                                innovation.getInnovationRound(),
                                authorDept,
                                InnovationSchedule.today())))
            throw new fit.iuh.shared.exception.MarkerTemplateValidationException(
                    submitted
                            ? "Đã quá hạn nộp, không thể chỉnh sửa hồ sơ đã nộp."
                            : "Sáng kiến đã nộp, không thể chỉnh sửa hồ sơ.");
        // "Lưu nháp": cho phép thiếu ô; bài đã nộp thì biểu mẫu phải luôn đủ
        boolean draft = !submitted && Boolean.TRUE.equals(request.getDraft());
        InnovationSchedule.requireSubmission(
                innovation.getInnovationRound(),
                innovation.getUser() == null || innovation.getUser().getDepartment() == null
                        ? null
                        : innovation.getUser().getDepartment().getId(),
                InnovationSchedule.today());
        fit.iuh.innovation.service.form.marker.TemplateEngines.requireV3(version);
        if (!java.util.Objects.equals(innovation.getCreatedBy(), currentUser()))
            throw new AppException(ErrorCode.UNAUTHORIZED);
        if (template.getStatus() != fit.iuh.innovation.entity.enums.TemplateStatus.ACTIVE)
            throw new fit.iuh.shared.exception.MarkerTemplateValidationException(
                    "Biểu mẫu chưa được kích hoạt. Vui lòng liên hệ quản trị viên.");
        var context = request.getContext();
        var sourceContext =
                context == null
                        ? new fit.iuh.innovation.dto.request.form.SourceContext(
                                innovation.getId(), null, null, null)
                        : new fit.iuh.innovation.dto.request.form.SourceContext(
                                innovation.getId(),
                                context.roundId(),
                                context.departmentId(),
                                context.rowBindings());
        // ô ký của trưởng đơn vị (bước 2) không do tác giả điền — ký sau khi Khoa duyệt
        // (UnitSignatureService)
        java.util.Map<String, Object> formData =
                request.getFormData() == null
                        ? null
                        : new java.util.LinkedHashMap<>(request.getFormData());
        if (formData != null && version.getFieldsV2Json() != null) {
            try {
                for (var f :
                        objectMapper.readValue(
                                version.getFieldsV2Json(),
                                fit.iuh.innovation.dto.request.form.MarkerFieldSchema[].class))
                    if (fit.iuh.innovation.service.form.UnitSignatureService.isUnitSignature(f))
                        formData.remove(f.name());
            } catch (RuntimeException unreadable) {
                /* mẫu hỏng: để render báo lỗi như cũ */
            }
        }
        var generated =
                markerDocumentService.generate(
                        template.getId(),
                        version.getId(),
                        formData,
                        "blank",
                        innovation,
                        sourceContext,
                        !draft);
        // filling the same form again replaces the previous file of this innovation
        for (var old : generatedDocumentRepository.findByInnovationId(innovation.getId())) {
            if (old.getId().equals(generated.getId())
                    || old.getFormTemplate() == null
                    || !old.getFormTemplate().getId().equals(template.getId())) continue;
            generatedDocumentRepository.delete(old);
            for (String key : new String[] {old.getDocxFilePath(), old.getPdfFilePath()}) {
                if (key == null) continue;
                try {
                    fileStorageService.delete(key);
                } catch (RuntimeException e) {
                    log.warn("Could not delete replaced document {}", key, e);
                }
            }
        }
        if (events != null && innovation.getStatus() != InnovationStatus.DRAFT)
            events.publishEvent(
                    new fit.iuh.innovation.ai.AiEvents.InnovationChanged(innovation.getId()));
        return generated.getId();
    }

    @Override
    @Transactional(readOnly = true)
    public java.util.List<fit.iuh.innovation.dto.response.form.InnovationDocumentResponse>
            listForInnovation(String innovationId) {
        Innovation innovation =
                innovationRepository
                        .findById(innovationId)
                        .orElseThrow(() -> new AppException(ErrorCode.INNOVATION_NOT_FOUND));
        innovationAccess.requireRead(innovation);
        return generatedDocumentRepository.findByInnovationId(innovationId).stream()
                .map(
                        d ->
                                new fit.iuh.innovation.dto.response.form.InnovationDocumentResponse(
                                        d.getId(),
                                        d.getGeneratedFileName(),
                                        d.getFormTemplate() == null
                                                ? null
                                                : d.getFormTemplate().getId(),
                                        d.getFormTemplate() == null
                                                ? null
                                                : d.getFormTemplate().getTemplateType(),
                                        d.getCreatedAt(),
                                        attachedFiles(d)))
                .sorted(
                        java.util.Comparator.comparing(
                                d -> d.templateType() == null ? "" : d.templateType()))
                .toList();
    }

    /**
     * Files the author attached in the form ("file" fields, also inside tables), read from the
     * saved values.
     */
    private java.util.List<
                    fit.iuh.innovation.dto.response.form.InnovationDocumentResponse.AttachedFile>
            attachedFiles(GeneratedDocument document) {
        if (document.getInputValuesJson() == null || document.getInputValuesJson().isBlank())
            return java.util.List.of();
        try {
            Object values = objectMapper.readValue(document.getInputValuesJson(), Object.class);
            return formAttachments.collect(values).stream()
                    .map(
                            f ->
                                    new fit.iuh.innovation.dto.response.form
                                            .InnovationDocumentResponse.AttachedFile(
                                            f.get("fileName"), f.get("fileToken")))
                    .toList();
        } catch (RuntimeException e) {
            log.warn(
                    "Không đọc được tệp đính kèm của tài liệu {}: {}",
                    document.getId(),
                    e.getMessage());
            return java.util.List.of();
        }
    }

    /** Mẫu 3 (biên bản họp đơn vị): Khoa cùng khoa / QLKH cũng mở được file người khác lập. */
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    fit.iuh.innovation.service.form.UnitMinutesService unitMinutes;

    @Override
    @Transactional(readOnly = true)
    public GeneratedDocument readable(String documentId) {
        GeneratedDocument doc =
                generatedDocumentRepository
                        .findById(documentId)
                        .orElseThrow(() -> new AppException(ErrorCode.DOCUMENT_NOT_FOUND));
        String user = currentUser();
        if (doc.getInnovation() != null) innovationAccess.requireRead(doc.getInnovation());
        else if (!java.util.Objects.equals(doc.getGeneratedBy(), user)
                && !(unitMinutes != null && unitMinutes.canRead(doc)))
            throw new AppException(ErrorCode.UNAUTHORIZED);
        return doc;
    }

    @Override
    @Transactional(readOnly = true)
    public fit.iuh.innovation.service.form.marker.MarkerDocumentService.SavedInput readInput(
            String documentId) {
        return markerDocumentService.savedInputOf(readable(documentId));
    }

    private static String currentUser() {
        var auth =
                org.springframework.security.core.context.SecurityContextHolder.getContext()
                        .getAuthentication();
        return auth == null ? null : auth.getName();
    }
}
