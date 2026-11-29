DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM ees_supplement_values old
        LEFT JOIN ees_form_submissions current ON current.id = old.id
        LEFT JOIN ees_period_templates form ON form.id = current.form_id
        WHERE current.id IS NULL
           OR form.period_id IS DISTINCT FROM old.period_id
           OR form.form_code IS DISTINCT FROM 'BO_SUNG:' || old.template_id
           OR coalesce(current.personal_evaluation_id, current.dossier_id) IS DISTINCT FROM old.owner_id
           OR (current.personal_evaluation_id IS NOT NULL) IS DISTINCT FROM (old.owner_type = 'PERSON')
           OR current.values_json IS DISTINCT FROM coalesce(old.values_json::jsonb, '{}'::jsonb)
           OR current.updated_by IS DISTINCT FROM old.updated_by
           OR current.updated_at IS DISTINCT FROM old.updated_at
    ) THEN
        RAISE EXCEPTION 'An EES supplement has missing or inconsistent migrated data. Reconcile it before removing the legacy table.';
    END IF;
END $$;

DROP TABLE ees_supplement_values;
