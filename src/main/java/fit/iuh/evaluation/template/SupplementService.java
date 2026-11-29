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
import fit.iuh.innovation.service.form.marker.MarkerValueValidator;
import fit.iuh.shared.exception.AppException;
import fit.iuh.shared.exception.ErrorCode;
import fit.iuh.shared.exception.MarkerTemplateValidationException;
import fit.iuh.shared.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * Mẫu bổ sung (deploy_v6): mẫu V3 loại EES:BO_SUNG được TC-HC gắn vào đợt, đối tượng của mẫu quyết định ai điền và ở đâu —
 * Viên chức (trang kê khai, giai đoạn 1), Đơn vị (trang hồ sơ đơn vị, giai đoạn 2).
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
    public record DossierItems(List<Item> unit, Map<String, List<Item>> persons) {}

    private final PeriodTemplateRepository pinned;
    private final FormSubmissionRepository values;
    private final MarkerValueValidator validator;
    private final EvaluationAccessPolicy access;
    private final PersonalEvaluationRepository evaluations;
    private final EmulationDossierRepository dossiers;
    private final UserRepository users;

    /** Nhóm người điền theo đối tượng của mẫu; null = đối tượng không điền mẫu bổ sung (Nhà trường). */
    public static FormSubmission.OwnerType ownerOf(String audience) {
        String a = audience == null ? "" : audience.toLowerCase(Locale.ROOT);
        if (a.startsWith("viên chức")) return FormSubmission.OwnerType.PERSON;
        if (a.startsWith("đơn vị")) return FormSubmission.OwnerType.UNIT;
        return null;
    }

    @Transactional(readOnly = true)
    public List<Item> items(String periodId, FormSubmission.OwnerType type, String ownerId) {
        requireRead(periodId, type, ownerId);
        return build(periodId, type, ownerId);
    }

    @Transactional
    public Item save(String periodId, FormSubmission.OwnerType type, String ownerId, String templateId, Map<String, Object> input) {
        requireWrite(periodId, type, ownerId);
        var template = templates(periodId, type).stream().filter(t -> t.templateId().equals(templateId)).findFirst()
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Mẫu bổ sung không thuộc đợt / đối tượng này."));
        Map<String, Object> v = input == null ? Map.of() : input;
        try {
            validator.validate(template.fields(), v, false); // lưu được khi chưa đủ; nộp mới bắt buộc đủ
        } catch (MarkerTemplateValidationException e) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Mẫu bổ sung \"" + template.name() + "\": " + e.getMessage());
        }
        String json;
        try {
            json = JSON.writeValueAsString(v);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new AppException(ErrorCode.INVALID_REQUEST, "Giá trị mẫu bổ sung không hợp lệ.");
        }
        boolean person = type == FormSubmission.OwnerType.PERSON;
        values.saveValues(java.util.UUID.randomUUID().toString(), template.formId(),
                person ? ownerId : null, person ? null : ownerId, json, access.currentUser().getPersonalId());
        return item(template, v);
    }

    /** Nộp: mọi mẫu bổ sung của đối tượng phải điền đủ, hợp lệ. */
    @Transactional(readOnly = true)
    public void requireComplete(String periodId, FormSubmission.OwnerType type, String ownerId) {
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

    /** Bộ hồ sơ đơn vị: mẫu bổ sung của đơn vị và của từng người (viên chức). */
    @Transactional(readOnly = true)
    public DossierItems byDossier(String dossierId) {
        EmulationDossier d = dossiers.findById(dossierId).orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy hồ sơ đơn vị."));
        if (!access.isSchool()) access.requireDepartment(d.getDepartmentId());
        String periodId = d.getPeriod().getId();
        List<String> userIds = users.findByDepartment_Id(d.getDepartmentId()).stream().map(u -> u.getId()).toList();
        List<PersonalEvaluation> evs = evaluations.findByPeriodIdAndUserIdIn(periodId, userIds);
        var personTemplates = templates(periodId, FormSubmission.OwnerType.PERSON);
        Map<String, List<FormSubmission>> submissionsByPerson = new LinkedHashMap<>();
        if (!evs.isEmpty() && !personTemplates.isEmpty()) {
            var submissions = values.findByPersonalEvaluationIdInAndFormIdIn(evs.stream().map(PersonalEvaluation::getId).toList(),
                    personTemplates.stream().map(Template::formId).toList());
            for (var submission : submissions) {
                submissionsByPerson.computeIfAbsent(submission.getPersonalEvaluationId(), key -> new ArrayList<>()).add(submission);
            }
        }
        Map<String, List<Item>> persons = new LinkedHashMap<>();
        for (PersonalEvaluation e : evs) {
            persons.put(e.getId(), build(personTemplates, submissionsByPerson.getOrDefault(e.getId(), List.of())));
        }
        return new DossierItems(build(periodId, FormSubmission.OwnerType.UNIT, dossierId), persons);
    }

    // ── nội bộ ──

    private record Template(String formId, String templateId, String versionId, String name, String audience,
                            List<MarkerFieldSchema> fields) {}

    private List<Template> templates(String periodId, FormSubmission.OwnerType type) {
        List<Template> out = new ArrayList<>();
        for (PeriodTemplate p : pinned.findByPeriodId(periodId)) {
            if (!p.getFormCode().startsWith(CODE_PREFIX)) continue;
            var v = p.getVersion();
            if (ownerOf(v.getFormTemplate().getTargetAudience()) != type) continue;
            List<MarkerFieldSchema> fields;
            try {
                fields = v.getFieldsV2Json() == null ? List.of() : List.of(JSON.readValue(v.getFieldsV2Json(), MarkerFieldSchema[].class));
            } catch (Exception e) {
                fields = List.of();
            }
            out.add(new Template(p.getId(), v.getFormTemplate().getId(), v.getId(), v.getFormTemplate().getName(), v.getFormTemplate().getTargetAudience(),
                    fields.stream().filter(f -> f != null && f.name() != null && EesInputFieldService.isInput(f, Set.of())).toList()));
        }
        return out;
    }

    private List<Item> build(String periodId, FormSubmission.OwnerType type, String ownerId) {
        var forms = templates(periodId, type);
        if (forms.isEmpty()) return List.of();
        var formIds = forms.stream().map(Template::formId).toList();
        var rows = type == FormSubmission.OwnerType.PERSON ? values.findByPersonalEvaluationIdAndFormIdIn(ownerId, formIds)
                : values.findByDossierIdAndFormIdIn(ownerId, formIds);
        return build(forms, rows);
    }

    private List<Item> build(List<Template> forms, List<FormSubmission> rows) {
        Map<String, String> jsonByForm = new LinkedHashMap<>();
        for (FormSubmission row : rows) jsonByForm.put(row.getFormId(), row.getValuesJson());
        return forms.stream().map(t -> item(t, readValues(jsonByForm.get(t.formId())))).toList();
    }

    private Item item(Template template, Map<String, Object> values) {
        boolean complete;
        try {
            validator.validate(template.fields(), values, true);
            complete = true;
        } catch (MarkerTemplateValidationException e) {
            complete = false;
        }
        return new Item(template.templateId(), template.versionId(), template.name(), template.audience(),
                template.fields(), values, complete);
    }

    private Map<String, Object> readValues(String json) {
        if (json == null) return Map.of();
        try {
            return JSON.readValue(json, new com.fasterxml.jackson.core.type.TypeReference<>() {});
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new IllegalStateException("Dữ liệu mẫu bổ sung đã lưu không hợp lệ.", e);
        }
    }

    private void requireRead(String periodId, FormSubmission.OwnerType type, String ownerId) {
        if (type == FormSubmission.OwnerType.UNIT) {
            EmulationDossier d = dossiers.findById(ownerId).orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy hồ sơ đơn vị."));
            requirePeriod(periodId, d.getPeriod().getId());
            if (!access.isSchool()) access.requireDepartment(d.getDepartmentId());
            return;
        }
        PersonalEvaluation e = evaluation(ownerId);
        requirePeriod(periodId, e.getPeriod().getId());
        if (access.isSchool()) return;
        var actor = access.currentUser();
        var owner = users.findById(e.getUserId()).orElse(null);
        if (!access.canViewEvaluation(actor, e, owner)) throw new AppException(ErrorCode.UNAUTHORIZED);
    }

    private void requireWrite(String periodId, FormSubmission.OwnerType type, String ownerId) {
        var actor = access.currentUser();
        switch (type) {
            case UNIT -> {
                EmulationDossier d = dossiers.findById(ownerId).orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy hồ sơ đơn vị."));
                requirePeriod(periodId, d.getPeriod().getId());
                access.requireDepartment(d.getDepartmentId());
                if (d.getStatus() != EmulationDossierStatus.DRAFT && d.getStatus() != EmulationDossierStatus.RETURNED)
                    throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ đơn vị đã nộp — không sửa mẫu bổ sung được.");
            }
            case PERSON -> {
                PersonalEvaluation e = evaluation(ownerId);
                requirePeriod(periodId, e.getPeriod().getId());
                if (!actor.getId().equals(e.getUserId())) throw new AppException(ErrorCode.UNAUTHORIZED, "Chỉ người kê khai điền mẫu bổ sung của mình.");
                if (e.getStatus() != null && e.getStatus() != PersonalEvaluationStatus.DRAFT && e.getStatus() != PersonalEvaluationStatus.RETURNED)
                    throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ đã nộp — không sửa mẫu bổ sung được.");
            }
        }
    }

    private void requirePeriod(String requested, String actual) {
        if (!actual.equals(requested)) throw new AppException(ErrorCode.INVALID_REQUEST, "Hồ sơ không thuộc đợt đánh giá này.");
    }

    private PersonalEvaluation evaluation(String id) {
        return evaluations.findById(id).orElseThrow(() -> new AppException(ErrorCode.INVALID_REQUEST, "Không tìm thấy hồ sơ cá nhân."));
    }
}
