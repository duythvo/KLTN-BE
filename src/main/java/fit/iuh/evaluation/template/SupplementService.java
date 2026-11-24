package fit.iuh.evaluation.template;

import com.fasterxml.jackson.databind.ObjectMapper;
import fit.iuh.evaluation.entity.EmulationDossier;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.enums.EmulationDossierStatus;
import fit.iuh.evaluation.entity.enums.PersonalEvaluationStatus;
import fit.iuh.evaluation.policy.EvaluationAccessPolicy;
import fit.iuh.evaluation.repository.EmulationDossierRepository;
import fit.iuh.evaluation.repository.PersonalEvaluationRepository;
import fit.iuh.innovation.dto.request.form.MarkerFieldSchema;
import fit.iuh.innovation.repository.form.TemplateVersionRepository;
import fit.iuh.innovation.service.form.marker.MarkerValueValidator;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

/**
 * Mẫu bổ sung (deploy_v6): mẫu V3 loại EES:BO_SUNG được TC-HC gắn vào đợt, đối tượng của mẫu quyết định ai điền và ở đâu —
 * Viên chức (trang kê khai, giai đoạn 1), Chi bộ (trang nhận xét, giai đoạn 2), Đơn vị (trang hồ sơ đơn vị, giai đoạn 3).
 * Ô nhập tự sinh từ biến của mẫu; nộp hồ sơ / nhận xét / hồ sơ đơn vị thì mẫu bổ sung bắt buộc phải điền hợp lệ.
 */
@Service
@RequiredArgsConstructor
public class SupplementService {

    public static final String TYPE = "EES:BO_SUNG";
    public static final String CODE_PREFIX = "BO_SUNG:";
    private static final ObjectMapper JSON = new ObjectMapper();

    public record Item(String templateId, String versionId, String name, String audience, List<MarkerFieldSchema> fields,
                       Map<String, Object> values, boolean complete) {}
    public record DossierItems(List<Item> unit, Map<String, List<Item>> persons, Map<String, List<Item>> party) {}

    private final PeriodTemplateRepository pinned;
    private final TemplateVersionRepository versions;
    private final SupplementValueRepository values;
    private final MarkerValueValidator validator;
    private final EvaluationAccessPolicy access;
    private final PersonalEvaluationRepository evaluations;
    private final EmulationDossierRepository dossiers;
    private final UserRepository users;

    /** Nhóm người điền theo đối tượng của mẫu; null = đối tượng không điền mẫu bổ sung (Nhà trường). */
    public static SupplementValue.OwnerType ownerOf(String audience) {
        String a = audience == null ? "" : audience.toLowerCase(Locale.ROOT);
        if (a.startsWith("viên chức")) return SupplementValue.OwnerType.PERSON;
        if (a.startsWith("chi bộ")) return SupplementValue.OwnerType.PARTY;
        if (a.startsWith("đơn vị")) return SupplementValue.OwnerType.UNIT;
        return null;
    }

    @Transactional(readOnly = true)
    public List<Item> items(String periodId, SupplementValue.OwnerType type, String ownerId) {
        requireRead(type, ownerId);
        return build(periodId, type, ownerId);
    }

    @Transactional
    public Item save(String periodId, SupplementValue.OwnerType type, String ownerId, String templateId, Map<String, Object> input) {
        requireWrite(type, ownerId);
        var template = templates(periodId, type).stream().filter(t -> t.templateId().equals(templateId)).findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Mẫu bổ sung không thuộc đợt / đối tượng này."));
        Map<String, Object> v = input == null ? Map.of() : input;
        try {
            validator.validate(template.fields(), v, false); // lưu được khi chưa đủ; nộp mới bắt buộc đủ
        } catch (MarkerTemplateValidationException e) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Mẫu bổ sung \"" + template.name() + "\": " + e.getMessage());
        }
        var row = values.findByTemplateIdAndOwnerTypeAndOwnerId(templateId, type, ownerId)
                .orElseGet(() -> SupplementValue.builder().periodId(periodId).templateId(templateId).ownerType(type).ownerId(ownerId).build());
        try {
            row.setValuesJson(JSON.writeValueAsString(v));
        } catch (Exception e) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Giá trị mẫu bổ sung không hợp lệ.");
        }
        row.setUpdatedAt(Instant.now());
        row.setUpdatedBy(access.currentUser().getPersonalId());
        values.save(row);
        return build(periodId, type, ownerId).stream().filter(i -> i.templateId().equals(templateId)).findFirst().orElseThrow();
    }

    /** Nộp: mọi mẫu bổ sung của đối tượng phải điền đủ, hợp lệ. */
    @Transactional(readOnly = true)
    public void requireComplete(String periodId, SupplementValue.OwnerType type, String ownerId) {
        // hồ sơ chưa lưu lần nào: chưa có giá trị mẫu bổ sung nào
        if (ownerId == null) {
            List<String> names = templates(periodId, type).stream().map(Template::name).toList();
            if (!names.isEmpty()) throw new AppException(ErrorCode.INVALID_REQUEST, "Chưa điền đủ mẫu bổ sung: " + String.join(", ", names) + ".");
            return;
        }
        List<String> missing = build(periodId, type, ownerId).stream().filter(i -> !i.complete()).map(Item::name).toList();
        if (!missing.isEmpty())
            throw new AppException(ErrorCode.INVALID_REQUEST, "Chưa điền đủ mẫu bổ sung: " + String.join(", ", missing) + ".");
    }

    /** Bộ hồ sơ đơn vị: mẫu bổ sung của đơn vị, của từng người (viên chức) và nhận xét chi bộ theo hồ sơ cá nhân. */
    @Transactional(readOnly = true)
    public DossierItems byDossier(String dossierId) {
        EmulationDossier d = dossiers.findById(dossierId).orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy hồ sơ đơn vị."));
        if (!access.isSchool()) access.requireDepartment(d.getDepartmentId());
        String periodId = d.getPeriod().getId();
        List<String> userIds = users.findByDepartment_Id(d.getDepartmentId()).stream().map(u -> u.getId()).toList();
        List<PersonalEvaluation> evs = evaluations.findByPeriodIdAndUserIdIn(periodId, userIds);
        Map<String, List<Item>> persons = new LinkedHashMap<>(), party = new LinkedHashMap<>();
        for (PersonalEvaluation e : evs) {
            persons.put(e.getId(), build(periodId, SupplementValue.OwnerType.PERSON, e.getId()));
            party.put(e.getId(), build(periodId, SupplementValue.OwnerType.PARTY, e.getId()));
        }
        return new DossierItems(build(periodId, SupplementValue.OwnerType.UNIT, dossierId), persons, party);
    }

    // ── nội bộ ──

    private record Template(String templateId, String versionId, String name, String audience, List<MarkerFieldSchema> fields) {}

    private List<Template> templates(String periodId, SupplementValue.OwnerType type) {
        List<Template> out = new ArrayList<>();
        for (PeriodTemplate p : pinned.findByPeriodId(periodId)) {
            if (!p.getFormCode().startsWith(CODE_PREFIX)) continue;
            var v = versions.findById(p.getVersionId()).orElse(null);
            if (v == null || ownerOf(v.getFormTemplate().getTargetAudience()) != type) continue;
            List<MarkerFieldSchema> fields;
            try {
                fields = v.getFieldsV2Json() == null ? List.of() : List.of(JSON.readValue(v.getFieldsV2Json(), MarkerFieldSchema[].class));
            } catch (Exception e) {
                fields = List.of();
            }
            out.add(new Template(p.getTemplateId(), p.getVersionId(), v.getFormTemplate().getName(), v.getFormTemplate().getTargetAudience(),
                    fields.stream().filter(f -> f != null && f.name() != null && EesInputFieldService.isInput(f, Set.of())).toList()));
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private List<Item> build(String periodId, SupplementValue.OwnerType type, String ownerId) {
        List<Item> out = new ArrayList<>();
        for (Template t : templates(periodId, type)) {
            Map<String, Object> v = values.findByTemplateIdAndOwnerTypeAndOwnerId(t.templateId(), type, ownerId).map(r -> {
                try {
                    return r.getValuesJson() == null ? Map.<String, Object>of() : (Map<String, Object>) JSON.readValue(r.getValuesJson(), Map.class);
                } catch (Exception e) {
                    return Map.<String, Object>of();
                }
            }).orElse(Map.of());
            boolean complete;
            try {
                validator.validate(t.fields(), v, true);
                complete = true;
            } catch (MarkerTemplateValidationException e) {
                complete = false;
            }
            out.add(new Item(t.templateId(), t.versionId(), t.name(), t.audience(), t.fields(), v, complete));
        }
        return out;
    }

    private void requireRead(SupplementValue.OwnerType type, String ownerId) {
        if (access.isSchool()) return;
        if (type == SupplementValue.OwnerType.UNIT) {
            EmulationDossier d = dossiers.findById(ownerId).orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy hồ sơ đơn vị."));
            access.requireDepartment(d.getDepartmentId());
            return;
        }
        PersonalEvaluation e = evaluation(ownerId);
        var actor = access.currentUser();
        var owner = users.findById(e.getUserId()).orElse(null);
        if (!access.canViewEvaluation(actor, e, owner)) throw new AppException(ErrorCode.UNAUTHORIZED);
    }

    private void requireWrite(SupplementValue.OwnerType type, String ownerId) {
        var actor = access.currentUser();
        switch (type) {
            case UNIT -> {
                EmulationDossier d = dossiers.findById(ownerId).orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy hồ sơ đơn vị."));
                access.requireDepartment(d.getDepartmentId());
                if (d.getStatus() != EmulationDossierStatus.DRAFT && d.getStatus() != EmulationDossierStatus.RETURNED)
                    throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ đơn vị đã nộp — không sửa mẫu bổ sung được.");
            }
            case PARTY -> {
                PersonalEvaluation e = evaluation(ownerId);
                String block = access.partyReviewBlock(actor, e);
                if (block != null) throw new AppException(ErrorCode.INVALID_REQUEST, block);
            }
            case PERSON -> {
                PersonalEvaluation e = evaluation(ownerId);
                if (!actor.getId().equals(e.getUserId())) throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ người kê khai điền mẫu bổ sung của mình.");
                if (e.getStatus() != null && e.getStatus() != PersonalEvaluationStatus.DRAFT && e.getStatus() != PersonalEvaluationStatus.RETURNED)
                    throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ đã nộp — không sửa mẫu bổ sung được.");
            }
        }
    }

    private PersonalEvaluation evaluation(String id) {
        return evaluations.findById(id).orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy hồ sơ cá nhân."));
    }
}
