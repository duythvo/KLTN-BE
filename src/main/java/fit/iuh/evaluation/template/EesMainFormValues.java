package fit.iuh.evaluation.template;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import fit.iuh.evaluation.entity.EmulationDossier;
import fit.iuh.evaluation.entity.PersonalEvaluation;
import fit.iuh.evaluation.entity.UnitEvaluation;
import fit.iuh.evaluation.entity.enums.EvaluationFormType;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Storage for built-in EES inputs. The public request and response shapes remain per workflow. */
@Service
@RequiredArgsConstructor
public class EesMainFormValues {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String REPORT = "report";
    private static final String CRITERIA = "criteria";
    private static final String EXTRA = "extra";
    private static final String LEGACY_MEETING_SUMMARY = "legacyMeetingSummary";
    private static final String MAU_06 = "MAU_06_CSTDCS";
    private static final String MAU_07 = "MAU_07_DON_VI";
    private static final String COLLECTIVE_REPORT = "COLLECTIVE_REPORT";
    private static final String OTHER_DOSSIER_INPUTS = "DOSSIER_EXTRA";
    private static final String PERSONAL_FORMS_SQL = "('MAU_01', 'MAU_02', 'MAU_06_CSTDCS')";
    private static final String DOSSIER_FORMS_SQL = """
            ('MAU_1_TO_TRINH', 'MAU_4_TAP_THE_LDTT', 'MAU_5_TAP_THE_LDXS', 'MAU_07_DON_VI',
             'COLLECTIVE_REPORT', 'DOSSIER_EXTRA')
            """.strip();
    private static final List<String> UNIT_FORMS = List.of("MAU_1_TO_TRINH", "MAU_4_TAP_THE_LDTT", "MAU_5_TAP_THE_LDXS", MAU_07);

    private final JdbcTemplate jdbc;

    public void loadPersonal(PersonalEvaluation evaluation) {
        applyPersonal(evaluation, read("personal_evaluation_id", evaluation.getId(), PERSONAL_FORMS_SQL));
    }

    public void loadPersonal(List<PersonalEvaluation> evaluations) {
        if (evaluations.isEmpty()) return;
        Map<String, Map<String, JsonNode>> byOwner = new HashMap<>();
        var statement = """
                SELECT s.personal_evaluation_id, f.form_code, s.values_json FROM ees_form_submissions s
                JOIN ees_period_templates f ON f.id = s.form_id
                WHERE s.personal_evaluation_id IN (:owners) AND f.form_code IN %s
                """.formatted(PERSONAL_FORMS_SQL);
        var owners = evaluations.stream().map(PersonalEvaluation::getId).toList();
        new NamedParameterJdbcTemplate(jdbc).query(statement, Map.of("owners", owners), rs -> {
            byOwner.computeIfAbsent(rs.getString(1), ignored -> new HashMap<>())
                    .put(rs.getString(2), structured(rs.getString(3)));
        });
        evaluations.forEach(evaluation -> applyPersonal(evaluation, byOwner.getOrDefault(evaluation.getId(), Map.of())));
    }

    private void applyPersonal(PersonalEvaluation evaluation, Map<String, JsonNode> forms) {
        var declaration = forms.getOrDefault(declarationCode(evaluation), JSON.createObjectNode());
        evaluation.setCriteriaScoresJson(raw(declaration.get(CRITERIA)));
        evaluation.setExtraValuesJson(raw(declaration.get(EXTRA)));
        evaluation.setStrengths(raw(declaration.get("strengths")));
        evaluation.setWeaknesses(raw(declaration.get("weaknesses")));
        evaluation.setRemedies(raw(declaration.get("remedies")));
        evaluation.setCstdcsReportJson(raw(forms.getOrDefault(MAU_06, JSON.createObjectNode()).get(REPORT)));
    }

    public void savePersonal(PersonalEvaluation evaluation, String actor) {
        var declaration = JSON.createObjectNode();
        declaration.set(CRITERIA, structured(evaluation.getCriteriaScoresJson()));
        declaration.set(EXTRA, structured(evaluation.getExtraValuesJson()));
        declaration.put("strengths", evaluation.getStrengths());
        declaration.put("weaknesses", evaluation.getWeaknesses());
        declaration.put("remedies", evaluation.getRemedies());
        String period = evaluation.getPeriod().getId();
        write(period, declarationCode(evaluation), evaluation.getId(), null, null, declaration, actor);
        savePersonalReport(evaluation, actor);
        // Old clients could change form type. Keep a single declaration for an evaluation.
        jdbc.update("""
                DELETE FROM ees_form_submissions s USING ees_period_templates f
                WHERE s.form_id = f.id AND s.personal_evaluation_id = ?
                  AND f.form_code IN ('MAU_01', 'MAU_02') AND f.form_code <> ?
                """, evaluation.getId(), declarationCode(evaluation));
    }

    public void savePersonalReport(PersonalEvaluation evaluation, String actor) {
        write(evaluation.getPeriod().getId(), MAU_06, evaluation.getId(), null, null,
                JSON.createObjectNode().set(REPORT, structured(evaluation.getCstdcsReportJson())), actor);
    }

    public void savePersonalExtras(PersonalEvaluation evaluation, String actor) {
        write(evaluation.getPeriod().getId(), declarationCode(evaluation), evaluation.getId(), null, null,
                JSON.createObjectNode().set(EXTRA, structured(evaluation.getExtraValuesJson())), actor);
    }

    public void loadDossier(EmulationDossier dossier) {
        var forms = read("dossier_id", dossier.getId(), DOSSIER_FORMS_SQL);
        dossier.setCollectiveReportJson(raw(forms.getOrDefault(COLLECTIVE_REPORT, JSON.createObjectNode()).get(REPORT)));
        var extra = JSON.createObjectNode();
        var other = forms.getOrDefault(OTHER_DOSSIER_INPUTS, JSON.createObjectNode()).get(EXTRA);
        if (other instanceof ObjectNode fields) extra.setAll(fields);
        for (var code : UNIT_FORMS) {
            var value = forms.getOrDefault(code, JSON.createObjectNode()).get(EXTRA);
            if (value != null && !value.isNull()) extra.set(code, value);
        }
        dossier.setExtraValuesJson(extra.toString());
    }

    public void saveDossier(EmulationDossier dossier, boolean saveExtras, String actor) {
        String period = dossier.getPeriod().getId();
        String owner = dossier.getId();
        write(period, COLLECTIVE_REPORT, null, owner, null,
                JSON.createObjectNode().set(REPORT, structured(dossier.getCollectiveReportJson())), actor);
        if (!saveExtras || !(structured(dossier.getExtraValuesJson()) instanceof ObjectNode values)) return;
        var other = values.deepCopy();
        for (var code : UNIT_FORMS) {
            var value = other.remove(code);
            write(period, code, null, owner, null, JSON.createObjectNode().set(EXTRA, value), actor);
        }
        write(period, OTHER_DOSSIER_INPUTS, null, owner, null,
                JSON.createObjectNode().set(EXTRA, other.isEmpty() ? NullNode.instance : other), actor);
    }

    public String unitCriteria(UnitEvaluation evaluation) {
        return raw(read("unit_evaluation_id", evaluation.getId(), "('MAU_07_DON_VI')")
                .getOrDefault(MAU_07, JSON.createObjectNode()).get(CRITERIA));
    }

    public boolean hasUnitCriteria(UnitEvaluation evaluation) {
        String criteria = unitCriteria(evaluation);
        return criteria != null && !criteria.isBlank();
    }

    public void loadUnit(UnitEvaluation evaluation) {
        var form = read("unit_evaluation_id", evaluation.getId(), "('MAU_07_DON_VI')")
                .getOrDefault(MAU_07, JSON.createObjectNode());
        evaluation.setCriteriaScoresJson(raw(form.get(CRITERIA)));
        evaluation.setMeetingMinutesSummary(raw(form.get(LEGACY_MEETING_SUMMARY)));
    }

    public void saveUnitCriteria(UnitEvaluation evaluation, String actor) {
        var payload = JSON.createObjectNode();
        payload.set(CRITERIA, structured(evaluation.getCriteriaScoresJson()));
        if (evaluation.getMeetingMinutesSummary() != null) payload.put(LEGACY_MEETING_SUMMARY, evaluation.getMeetingMinutesSummary());
        write(evaluation.getPeriod().getId(), MAU_07, null, null, evaluation.getId(), payload, actor);
    }

    private Map<String, JsonNode> read(String ownerColumn, String ownerId, String codes) {
        if (ownerId == null) return Map.of();
        Map<String, JsonNode> rows = new HashMap<>();
        jdbc.query("""
                SELECT f.form_code, s.values_json FROM ees_form_submissions s
                JOIN ees_period_templates f ON f.id = s.form_id
                WHERE s.%s = ? AND f.form_code IN %s
                """.formatted(ownerColumn, codes), rs -> {
            rows.put(rs.getString(1), structured(rs.getString(2)));
        }, ownerId);
        return rows;
    }

    private void write(String period, String code, String person, String dossier, String unit, ObjectNode payload, String actor) {
        var ids = findForm(period, code);
        boolean empty = payload.properties().stream().allMatch(entry -> entry.getValue().isNull());
        if (ids.isEmpty()) {
            if (empty) return;
            jdbc.update("""
                    INSERT INTO ees_period_templates (id, period_id, form_code, created_at) VALUES (?, ?, ?, now())
                    ON CONFLICT (period_id, form_code) DO NOTHING
                    """, UUID.randomUUID().toString(), period, code);
            ids = findForm(period, code);
        }
        if (empty) {
            jdbc.update("""
                    UPDATE ees_form_submissions SET values_json = values_json || CAST(? AS jsonb),
                        updated_by = ?, updated_at = now()
                    WHERE form_id = ? AND personal_evaluation_id IS NOT DISTINCT FROM ?
                      AND dossier_id IS NOT DISTINCT FROM ? AND unit_evaluation_id IS NOT DISTINCT FROM ?
                      AND NOT values_json @> CAST(? AS jsonb)
                    """, payload.toString(), actor, ids.getFirst(), person, dossier, unit, payload.toString());
            return;
        }
        jdbc.update("""
                INSERT INTO ees_form_submissions (id, form_id, personal_evaluation_id, dossier_id, unit_evaluation_id,
                                                  values_json, updated_by)
                VALUES (?, ?, ?, ?, ?, CAST(? AS jsonb), ?)
                ON CONFLICT ON CONSTRAINT uk_ees_form_submission_owner DO UPDATE
                SET values_json = ees_form_submissions.values_json || EXCLUDED.values_json,
                    updated_by = EXCLUDED.updated_by, updated_at = EXCLUDED.updated_at
                WHERE ees_form_submissions.values_json IS DISTINCT FROM
                      ees_form_submissions.values_json || EXCLUDED.values_json
                """, UUID.randomUUID().toString(), ids.getFirst(), person, dossier, unit, payload.toString(), actor);
    }

    private List<String> findForm(String period, String code) {
        return jdbc.queryForList("SELECT id FROM ees_period_templates WHERE period_id = ? AND form_code = ?", String.class, period, code);
    }

    private static String declarationCode(PersonalEvaluation evaluation) {
        return evaluation.getFormType() == EvaluationFormType.MAU_02_NGUOI_LAO_DONG
                || evaluation.getFormType() == EvaluationFormType.MAU_06_NGUOI_LAO_DONG ? "MAU_02" : "MAU_01";
    }

    private static JsonNode structured(String raw) {
        if (raw == null) return NullNode.instance;
        try {
            var node = JSON.readTree(raw);
            if (node != null && node.isContainerNode()) return node;
        } catch (JsonProcessingException ignored) {
            // Preserve old free-text payloads exactly.
        }
        return JSON.getNodeFactory().textNode(raw);
    }

    private static String raw(JsonNode node) {
        return node == null || node.isNull() ? null : node.isTextual() ? node.asText() : node.toString();
    }
}
