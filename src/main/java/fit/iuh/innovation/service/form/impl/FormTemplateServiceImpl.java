package fit.iuh.innovation.service.form.impl;

import fit.iuh.innovation.dto.response.form.*;
import fit.iuh.innovation.entity.*;
import fit.iuh.innovation.entity.enums.TemplateStatus;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.innovation.repository.form.*;
import fit.iuh.innovation.repository.innovation.InnovationRoundRepository;
import fit.iuh.innovation.service.form.FormTemplateService;
import fit.iuh.shared.service.storage.FileStorageService;
import fit.iuh.innovation.service.form.marker.MarkerTemplateService;
import fit.iuh.innovation.service.form.marker.TemplateEngines;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.ObjectMapper;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Implementation of {@link FormTemplateService}: the lifecycle of templates (activate, list, library, clone,
 * delete). Templates are made and edited in the v3 Word editor and saved by {@link MarkerTemplateService}.
 */
@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
@Slf4j
public class FormTemplateServiceImpl implements FormTemplateService {

    /** Kiểm tra mẫu đánh giá viên chức đang được dùng (bảng của phân hệ Đánh giá); null trong test cũ. */
    @lombok.experimental.NonFinal
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    org.springframework.jdbc.core.JdbcTemplate jdbc;

    FormTemplateRepository formTemplateRepository;
    InnovationRoundRepository innovationRoundRepository;
    TemplateVersionRepository templateVersionRepository;
    GeneratedDocumentRepository generatedDocumentRepository;
    FileStorageService fileStorageService;
    ObjectMapper objectMapper;
    MarkerTemplateService markerTemplates;

    // ── Lifecycle ──────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public void activateTemplate(String templateId) {
        FormTemplate template = findTemplateOrThrow(templateId);
        fit.iuh.innovation.service.form.TemplateModuleAccess.require(template.getTemplateType());
        if (template.getStatus() == TemplateStatus.ACTIVE) {
            throw new AppException(ErrorCode.TEMPLATE_ALREADY_ACTIVE);
        }
        fit.iuh.innovation.service.form.TemplateRoundGuard.requireEditable(template.getInnovationRound(), template.getTemplateType());
        var version = templateVersionRepository.findTopByFormTemplateIdOrderByVersionNumberDesc(templateId).orElse(null);
        TemplateEngines.requireV3(version);
        if (version.getFieldsV2Json() == null || objectMapper.readTree(version.getFieldsV2Json()).isEmpty()) {
            throw new AppException(ErrorCode.TEMPLATE_FIELD_NOT_FOUND);
        }
        template.setStatus(TemplateStatus.ACTIVE);
        template.setUpdatedBy(getCurrentUserId());
        formTemplateRepository.save(template);
        log.info("Template activated: {}", templateId);
    }

    @Override
    @Transactional(noRollbackFor = AppException.class) // lịch tự kích hoạt bỏ qua đợt thiếu mẫu, không huỷ cả lượt
    public void activateRoundTemplates(String roundId, boolean requireForms) {
        var active = new java.util.HashSet<String>();
        for (FormTemplate template : formTemplateRepository.findByInnovationRoundId(roundId)) {
            if (template.getStatus() == TemplateStatus.DRAFT) {
                var version = templateVersionRepository.findTopByFormTemplateIdOrderByVersionNumberDesc(template.getId()).orElse(null);
                if (version == null || !TemplateEngines.isV3(version) || version.getFieldsV2Json() == null
                        || objectMapper.readTree(version.getFieldsV2Json()).isEmpty()) continue; // chưa cấu hình xong: để nháp
                template.setStatus(TemplateStatus.ACTIVE);
                template.setUpdatedBy(getCurrentUserId());
                formTemplateRepository.save(template);
            }
            if (template.getStatus() == TemplateStatus.ACTIVE && template.getTemplateType() != null)
                active.add(template.getTemplateType().toUpperCase());
        }
        if (!requireForms) return;
        var missing = java.util.stream.Stream.of("MAU_1", "MAU_2").filter(t -> !active.contains(t))
                .map(t -> t.equals("MAU_1") ? "Mẫu 1" : "Mẫu 2").toList();
        if (!missing.isEmpty())
            throw new AppException(ErrorCode.INVALID_KEY, "Đợt chưa có " + String.join(", ", missing)
                    + " đã cấu hình. Hãy lấy mẫu từ thư viện hoặc thêm mẫu mới cho đợt trước khi kích hoạt.");
    }

    // ── Queries ────────────────────────────────────────────────────────────────

    @Override
    @Transactional(readOnly = true)
    public FormTemplateDetailResponse getTemplateDetail(String templateId) {
        return toDetailResponse(findTemplateOrThrow(templateId));
    }

    @Override
    @Transactional(readOnly = true)
    public List<FormTemplateListResponse> getTemplatesByRound(String innovationRoundId) {
        if (!innovationRoundRepository.existsById(innovationRoundId)) {
            throw new AppException(ErrorCode.INNOVATION_ROUND_NOT_FOUND);
        }
        return formTemplateRepository.findByInnovationRoundId(innovationRoundId).stream()
                .map(this::toListResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<FormTemplateListResponse> getAllTemplates() {
        return formTemplateRepository.findAll().stream()
                .filter(t -> fit.iuh.innovation.service.form.TemplateModuleAccess.canManage(t.getTemplateType()))
                .map(this::toListResponse)
                .sorted(Comparator.comparing(FormTemplateListResponse::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(readOnly = true)
    public List<FormTemplateListResponse> getLibraryTemplates() {
        // thư viện của module sáng kiến: mẫu đánh giá viên chức không lấy vào đợt sáng kiến được
        return formTemplateRepository.findByIsLibraryTemplateTrue().stream()
                .filter(t -> !fit.iuh.innovation.service.form.TemplateModuleAccess.isEes(t.getTemplateType()))
                .map(this::toListResponse)
                .collect(Collectors.toList());
    }

    @Override
    @Transactional
    public FormTemplateDetailResponse toggleLibraryTemplate(String templateId, boolean isLibrary) {
        FormTemplate template = findTemplateOrThrow(templateId);
        fit.iuh.innovation.service.form.TemplateModuleAccess.require(template.getTemplateType());
        template.setIsLibraryTemplate(isLibrary);
        template = formTemplateRepository.save(template);
        log.info("Toggled library flag for template {}: {}", templateId, isLibrary);
        return toDetailResponse(template);
    }

    @Override
    @Transactional
    public String announcementTemplate(String roundId, String templateType) {
        if (!java.util.Set.of("MAU_3", "MAU_4", "MAU_5").contains(templateType))
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chỉ Mẫu 3, Mẫu 4 hoặc Mẫu 5.");
        innovationRoundRepository.findById(roundId).orElseThrow(() -> new AppException(ErrorCode.INNOVATION_ROUND_NOT_FOUND));
        java.util.Comparator<FormTemplate> newest = java.util.Comparator.comparing(FormTemplate::getCreatedAt, java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder()));
        var own = formTemplateRepository.findByInnovationRoundId(roundId).stream()
                .filter(t -> templateType.equals(t.getTemplateType()))
                .max(java.util.Comparator.comparing((FormTemplate t) -> t.getStatus() == TemplateStatus.ACTIVE).thenComparing(newest));
        if (own.isPresent()) return own.get().getId();
        var library = formTemplateRepository.findByIsLibraryTemplateTrue().stream()
                .filter(t -> templateType.equals(t.getTemplateType()))
                .filter(t -> templateVersionRepository.findTopByFormTemplateIdOrderByVersionNumberDesc(t.getId()).map(TemplateEngines::isV3).orElse(false))
                .max(newest)
                .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_NOT_FOUND, "Thư viện chưa có Mẫu " + templateType.substring(4) + "."));
        // lấy mẫu thư viện vào đợt rồi bật dùng ngay; không qua quyền "quản lý mẫu" vì Khoa cũng lập Mẫu 3 (quyền gọi kiểm ở controller)
        TemplateEngines.requireV3(templateVersionRepository.findTopByFormTemplateIdOrderByVersionNumberDesc(library.getId()).orElse(null));
        String clonedId = fit.iuh.innovation.service.form.TemplateModuleAccess.asSystem(() -> markerTemplates.cloneTemplate(library.getId(), roundId)).id();
        formTemplateRepository.findById(clonedId).ifPresent(t -> { t.setStatus(TemplateStatus.ACTIVE); formTemplateRepository.save(t); });
        return clonedId;
    }

    /** Copies a v3 template (its Word files and field schema) into a round or the library. */
    @Override
    @Transactional
    public FormTemplateDetailResponse cloneTemplateToRound(String templateId, String targetRoundId) {
        FormTemplate source = findTemplateOrThrow(templateId);
        fit.iuh.innovation.service.form.TemplateModuleAccess.require(source.getTemplateType());
        if (fit.iuh.innovation.service.form.TemplateModuleAccess.isEes(source.getTemplateType()) && targetRoundId != null)
            throw new AppException(ErrorCode.INVALID_REQUEST, "Biểu mẫu đánh giá viên chức không gắn vào đợt sáng kiến.");
        TemplateEngines.requireV3(templateVersionRepository.findTopByFormTemplateIdOrderByVersionNumberDesc(templateId).orElse(null));
        String clonedId = markerTemplates.cloneTemplate(templateId, targetRoundId).id();
        // đợt đang hoạt động: mẫu lấy vào dùng được ngay, không phải kích hoạt riêng
        var round = targetRoundId == null ? null : innovationRoundRepository.findById(targetRoundId).orElse(null);
        if (round != null && round.getInnovationRoundStatus() == fit.iuh.innovation.entity.enums.InnovationRoundStatus.ACTIVE)
            activateRoundTemplates(targetRoundId, false);
        return getTemplateDetail(clonedId);
    }

    // ── Delete ─────────────────────────────────────────────────────────────────

    @Override
    @Transactional
    public void removeTemplateFromRound(String templateId, String roundId) {
        FormTemplate template = findTemplateOrThrow(templateId);
        if (template.getInnovationRound() == null || !roundId.equals(template.getInnovationRound().getId())) {
            throw new AppException(ErrorCode.TEMPLATE_NOT_FOUND);
        }
        fit.iuh.innovation.service.form.TemplateModuleAccess.require(template.getTemplateType());
        fit.iuh.innovation.service.form.TemplateRoundGuard.requireEditable(template.getInnovationRound());
        // Detach only: keep files and generated documents, and avoid the round collection's orphan removal.
        template.setInnovationRound(null);
        formTemplateRepository.save(template);
    }

    @Override
    @Transactional
    public void deleteTemplate(String templateId) {
        FormTemplate template = findTemplateOrThrow(templateId);
        fit.iuh.innovation.service.form.TemplateModuleAccess.require(template.getTemplateType());
        fit.iuh.innovation.service.form.TemplateRoundGuard.requireEditable(template.getInnovationRound());
        requireNotUsedByEvaluation(template.getId());

        List<GeneratedDocument> genDocs = generatedDocumentRepository.findByFormTemplateId(template.getId());
        // deleting would also delete the Mẫu files of submitted innovations
        if (genDocs.stream().anyMatch(gd -> gd.getInnovation() != null && gd.getInnovation().getStatus() != null
                && gd.getInnovation().getStatus() != fit.iuh.innovation.entity.enums.InnovationStatus.DRAFT)) {
            throw new fit.iuh.shared.exception.MarkerTemplateValidationException(
                    "Mẫu đã được dùng cho hồ sơ đã nộp; hãy gỡ mẫu khỏi đợt thay vì xóa.");
        }
        for (GeneratedDocument gd : genDocs) {
            deleteQuietly(gd.getDocxFilePath());
            deleteQuietly(gd.getPdfFilePath());
        }
        generatedDocumentRepository.deleteAll(genDocs);

        List<TemplateVersion> versions = templateVersionRepository.findByFormTemplateIdOrderByVersionNumberDesc(template.getId());

        for (TemplateVersion v : versions) {
            Stream.of(v.getOriginalFilePath(), v.getCompiledFilePath(), v.getFileKey())
                    .filter(Objects::nonNull).distinct().forEach(this::deleteQuietly);
        }
        templateVersionRepository.deleteAll(versions);
        deleteQuietly(template.getTemplateFilePath());

        if (template.getInnovationRound() != null && template.getInnovationRound().getFormTemplates() != null) {
            template.getInnovationRound().getFormTemplates().remove(template);
        }
        formTemplateRepository.delete(template);
        log.info("Template deleted: {}", templateId);
    }

    // ── Private helpers ────────────────────────────────────────────────────────

    /**
     * Mẫu đợt đánh giá đã ghim hoặc bộ hồ sơ đã chốt đang dùng (2026-11-28): xóa sẽ làm hồ sơ không tạo được file — chặn.
     * Mẫu sáng kiến không có trong hai bảng này nên không bị ảnh hưởng.
     */
    private void requireNotUsedByEvaluation(String templateId) {
        if (jdbc == null) return;
        List<String> periods = jdbc.queryForList("""
                select distinct p.name from ees_period_templates t
                join ees_evaluation_periods p on p.id = t.period_id
                join template_version v on v.template_version_id = t.template_version_id
                where v.form_template_id = ?
                """, String.class, templateId);
        if (!periods.isEmpty())
            throw new fit.iuh.shared.exception.MarkerTemplateValidationException("Mẫu đang được đợt đánh giá dùng ("
                    + String.join(", ", periods) + ") — không xóa được; muốn đổi mẫu thì tạo phiên bản mới.");
        Integer frozen = jdbc.queryForObject("select count(*) from ees_dossier_snapshot where template_id = ?", Integer.class, templateId);
        if (frozen != null && frozen > 0)
            throw new fit.iuh.shared.exception.MarkerTemplateValidationException("Mẫu đã dùng cho bộ hồ sơ đã nộp (" + frozen
                    + " tài liệu) — không xóa được.");
    }

    private void deleteQuietly(String key) {
        if (key == null) return;
        try {
            fileStorageService.delete(key);
        } catch (Exception ignored) {
            // a file already gone does not block deleting the template
        }
    }

    private FormTemplate findTemplateOrThrow(String templateId) {
        return formTemplateRepository.findById(templateId)
                .orElseThrow(() -> new AppException(ErrorCode.TEMPLATE_NOT_FOUND));
    }

    private FormTemplateDetailResponse toDetailResponse(FormTemplate template) {
        var latestVersion = templateVersionRepository.findTopByFormTemplateIdOrderByVersionNumberDesc(template.getId()).orElse(null);
        return FormTemplateDetailResponse.builder()
                .id(template.getId())
                .name(template.getName())
                .description(template.getDescription())
                .originalFileName(template.getOriginalFileName())
                .status(template.getStatus())
                .templateType(template.getTemplateType())
                .targetAudience(template.getTargetAudience())
                .isLibraryTemplate(Boolean.TRUE.equals(template.getIsLibraryTemplate()))
                .innovationRoundId(template.getInnovationRound() != null ? template.getInnovationRound().getId() : null)
                .innovationRoundName(template.getInnovationRound() != null ? template.getInnovationRound().getName() : null)
                .createdAt(template.getCreatedAt())
                .updatedAt(template.getUpdatedAt())
                .createdBy(template.getCreatedBy())
                .engineVersion(TemplateEngines.resolve(latestVersion))
                .version(TemplateVersionInfo.from(latestVersion))
                .build();
    }

    private FormTemplateListResponse toListResponse(FormTemplate template) {
        var latestVersion = templateVersionRepository.findTopByFormTemplateIdOrderByVersionNumberDesc(template.getId()).orElse(null);
        return FormTemplateListResponse.builder()
                .id(template.getId())
                .name(template.getName())
                .description(template.getDescription())
                .originalFileName(template.getOriginalFileName())
                .status(template.getStatus())
                .templateType(template.getTemplateType())
                .targetAudience(template.getTargetAudience())
                .isLibraryTemplate(Boolean.TRUE.equals(template.getIsLibraryTemplate()))
                .fieldCount(latestVersion != null && latestVersion.getFieldsV2Json() != null
                        ? objectMapper.readTree(latestVersion.getFieldsV2Json()).size() : 0)
                .engineVersion(TemplateEngines.resolve(latestVersion))
                .innovationRoundId(template.getInnovationRound() != null ? template.getInnovationRound().getId() : null)
                .innovationRoundName(template.getInnovationRound() != null ? template.getInnovationRound().getName() : null)
                .createdAt(template.getCreatedAt())
                .createdBy(template.getCreatedBy())
                .build();
    }

    private String getCurrentUserId() {
        try {
            return SecurityContextHolder.getContext().getAuthentication().getName();
        } catch (Exception e) {
            return null;
        }
    }
}
