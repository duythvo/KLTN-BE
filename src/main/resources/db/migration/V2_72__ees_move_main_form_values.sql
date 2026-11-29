-- Built-in forms in pre-V3 periods can still use their existing render fallback.
-- They need a stable form row for their inputs, even if no V3 version was pinned.
ALTER TABLE ees_period_templates ALTER COLUMN template_version_id DROP NOT NULL;
ALTER TABLE ees_period_templates ADD CONSTRAINT ck_ees_supplement_version
    CHECK (form_code NOT LIKE 'BO_SUNG:%' OR template_version_id IS NOT NULL);

ALTER TABLE ees_form_submissions ADD COLUMN unit_evaluation_id varchar(36)
    REFERENCES ees_unit_evaluations (id) ON DELETE CASCADE;
ALTER TABLE ees_form_submissions DROP CONSTRAINT ck_ees_form_submission_owner;
ALTER TABLE ees_form_submissions ADD CONSTRAINT ck_ees_form_submission_owner
    CHECK (num_nonnulls(personal_evaluation_id, dossier_id, unit_evaluation_id) = 1);
ALTER TABLE ees_form_submissions DROP CONSTRAINT uk_ees_form_submission_owner;
ALTER TABLE ees_form_submissions ADD CONSTRAINT uk_ees_form_submission_owner
    UNIQUE NULLS NOT DISTINCT (form_id, personal_evaluation_id, dossier_id, unit_evaluation_id);
CREATE INDEX idx_ees_form_submission_unit_evaluation
    ON ees_form_submissions (unit_evaluation_id) WHERE unit_evaluation_id IS NOT NULL;

-- Take the backfill and column removal in one transaction so old writes cannot race the copy.
LOCK TABLE ees_personal_evaluations, ees_emulation_dossiers, ees_unit_evaluations IN ACCESS EXCLUSIVE MODE;

-- Preserve old free-text or malformed payloads as JSON strings. Valid objects and arrays remain structured.
CREATE FUNCTION pg_temp.ees_form_value(raw text) RETURNS jsonb LANGUAGE sql AS $$
    SELECT CASE
        WHEN raw IS NULL THEN NULL
        WHEN pg_input_is_valid(raw, 'jsonb') THEN
            CASE WHEN jsonb_typeof(raw::jsonb) IN ('object', 'array') THEN raw::jsonb ELSE to_jsonb(raw) END
        ELSE to_jsonb(raw)
    END
$$;

CREATE TEMP TABLE ees_main_form_backfill ON COMMIT DROP AS
WITH dossier_values AS (
    SELECT d.*, pg_temp.ees_form_value(d.extra_values_json) AS extras FROM ees_emulation_dossiers d
)
SELECT e.period_id,
       CASE WHEN e.form_type IN ('MAU_02_NGUOI_LAO_DONG', 'MAU_06_NGUOI_LAO_DONG') THEN 'MAU_02' ELSE 'MAU_01' END AS code,
       e.id AS person_id, NULL::varchar AS dossier_id, NULL::varchar AS unit_id,
       jsonb_build_object('criteria', pg_temp.ees_form_value(e.criteria_scores_json::text),
           'extra', pg_temp.ees_form_value(e.extra_values_json),
           'strengths', e.strengths, 'weaknesses', e.weaknesses, 'remedies', e.remedies) AS payload,
       coalesce(e.updated_at, e.created_at, now()) AS changed_at, coalesce(e.updated_by, e.created_by) AS actor
FROM ees_personal_evaluations e
WHERE num_nonnulls(e.criteria_scores_json, e.extra_values_json, e.strengths, e.weaknesses, e.remedies) > 0
UNION ALL
SELECT e.period_id, 'MAU_06_CSTDCS', e.id, NULL, NULL,
       jsonb_build_object('report', pg_temp.ees_form_value(e.cstdcs_report_json::text)),
       coalesce(e.updated_at, e.created_at, now()), coalesce(e.updated_by, e.created_by)
FROM ees_personal_evaluations e WHERE e.cstdcs_report_json IS NOT NULL
UNION ALL
SELECT d.period_id, 'COLLECTIVE_REPORT', NULL, d.id, NULL,
       jsonb_build_object('report', pg_temp.ees_form_value(d.collective_report_json)),
       coalesce(d.updated_at, d.created_at, now()), coalesce(d.updated_by, d.created_by)
FROM dossier_values d WHERE d.collective_report_json IS NOT NULL
UNION ALL
SELECT d.period_id, extra.key, NULL, d.id, NULL, jsonb_build_object('extra', extra.value),
       coalesce(d.updated_at, d.created_at, now()), coalesce(d.updated_by, d.created_by)
FROM dossier_values d
CROSS JOIN LATERAL jsonb_each(CASE WHEN jsonb_typeof(d.extras) = 'object' THEN d.extras ELSE '{}'::jsonb END) extra
WHERE extra.key IN ('MAU_1_TO_TRINH', 'MAU_4_TAP_THE_LDTT', 'MAU_5_TAP_THE_LDXS', 'MAU_07_DON_VI')
UNION ALL
SELECT d.period_id, 'DOSSIER_EXTRA', NULL, d.id, NULL,
       jsonb_build_object('extra', CASE WHEN jsonb_typeof(d.extras) = 'object'
           THEN d.extras - ARRAY['MAU_1_TO_TRINH', 'MAU_4_TAP_THE_LDTT', 'MAU_5_TAP_THE_LDXS', 'MAU_07_DON_VI']
           ELSE d.extras END),
       coalesce(d.updated_at, d.created_at, now()), coalesce(d.updated_by, d.created_by)
FROM dossier_values d WHERE d.extras IS NOT NULL
  AND CASE WHEN jsonb_typeof(d.extras) = 'object'
      THEN d.extras - ARRAY['MAU_1_TO_TRINH', 'MAU_4_TAP_THE_LDTT', 'MAU_5_TAP_THE_LDXS', 'MAU_07_DON_VI'] <> '{}'::jsonb
      ELSE true END
UNION ALL
SELECT u.period_id, 'MAU_07_DON_VI', NULL, NULL, u.id,
       jsonb_build_object('criteria', pg_temp.ees_form_value(u.criteria_scores_json),
                          'legacyMeetingSummary', u.meeting_minutes_summary),
       coalesce(u.updated_at, u.created_at, now()), coalesce(u.updated_by, u.created_by)
FROM ees_unit_evaluations u WHERE num_nonnulls(u.criteria_scores_json, u.meeting_minutes_summary) > 0;

INSERT INTO ees_period_templates (id, period_id, form_code, created_at)
SELECT gen_random_uuid()::text, key.period_id, key.code, now()
FROM (SELECT DISTINCT period_id, code FROM ees_main_form_backfill) key
ON CONFLICT (period_id, form_code) DO NOTHING;

INSERT INTO ees_form_submissions (id, form_id, personal_evaluation_id, dossier_id, unit_evaluation_id,
                                  values_json, updated_at, updated_by)
SELECT gen_random_uuid()::text, f.id, b.person_id, b.dossier_id, b.unit_id, b.payload, b.changed_at, b.actor
FROM ees_main_form_backfill b
JOIN ees_period_templates f ON f.period_id = b.period_id AND f.form_code = b.code;

DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM ees_main_form_backfill b
        LEFT JOIN ees_period_templates f ON f.period_id = b.period_id AND f.form_code = b.code
        LEFT JOIN ees_form_submissions s ON s.form_id = f.id
            AND s.personal_evaluation_id IS NOT DISTINCT FROM b.person_id
            AND s.dossier_id IS NOT DISTINCT FROM b.dossier_id
            AND s.unit_evaluation_id IS NOT DISTINCT FROM b.unit_id
        WHERE s.values_json IS DISTINCT FROM b.payload
    ) THEN
        RAISE EXCEPTION 'Main EES form data differs from the original data.';
    END IF;
END $$;

ALTER TABLE ees_personal_evaluations
    DROP COLUMN criteria_scores_json, DROP COLUMN cstdcs_report_json, DROP COLUMN extra_values_json,
    DROP COLUMN strengths, DROP COLUMN weaknesses, DROP COLUMN remedies;
ALTER TABLE ees_emulation_dossiers DROP COLUMN collective_report_json, DROP COLUMN extra_values_json;
ALTER TABLE ees_unit_evaluations DROP COLUMN criteria_scores_json, DROP COLUMN meeting_minutes_summary;
