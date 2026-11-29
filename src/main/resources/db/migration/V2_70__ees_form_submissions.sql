CREATE TABLE ees_form_submissions (
    id varchar(36) PRIMARY KEY,
    form_id varchar(36) NOT NULL REFERENCES ees_period_templates (id),
    personal_evaluation_id varchar(36) REFERENCES ees_personal_evaluations (id) ON DELETE CASCADE,
    dossier_id varchar(36) REFERENCES ees_emulation_dossiers (id) ON DELETE CASCADE,
    values_json jsonb NOT NULL CHECK (jsonb_typeof(values_json) = 'object'),
    updated_at timestamptz NOT NULL DEFAULT now(),
    updated_by varchar(100),
    CONSTRAINT ck_ees_form_submission_owner CHECK (num_nonnulls(personal_evaluation_id, dossier_id) = 1),
    CONSTRAINT uk_ees_form_submission_owner UNIQUE NULLS NOT DISTINCT (form_id, personal_evaluation_id, dossier_id)
);

CREATE INDEX idx_ees_form_submission_person ON ees_form_submissions (personal_evaluation_id) WHERE personal_evaluation_id IS NOT NULL;
CREATE INDEX idx_ees_form_submission_dossier ON ees_form_submissions (dossier_id) WHERE dossier_id IS NOT NULL;

INSERT INTO ees_form_submissions (id, form_id, personal_evaluation_id, dossier_id, values_json, updated_at, updated_by)
SELECT s.id, p.id, e.id, d.id, coalesce(s.values_json::jsonb, '{}'::jsonb), s.updated_at, s.updated_by
FROM ees_supplement_values s
JOIN ees_period_templates p ON p.period_id = s.period_id AND p.form_code = 'BO_SUNG:' || s.template_id
LEFT JOIN ees_personal_evaluations e ON s.owner_type = 'PERSON' AND e.id = s.owner_id AND e.period_id = p.period_id
LEFT JOIN ees_emulation_dossiers d ON s.owner_type = 'UNIT' AND d.id = s.owner_id AND d.period_id = p.period_id
WHERE e.id IS NOT NULL OR d.id IS NOT NULL;

DO $$
BEGIN
    IF (SELECT count(*) FROM ees_supplement_values) <> (SELECT count(*) FROM ees_form_submissions) THEN
        RAISE EXCEPTION 'An EES supplement has a missing period form or owner. Reconcile it before retrying the migration.';
    END IF;
END $$;
