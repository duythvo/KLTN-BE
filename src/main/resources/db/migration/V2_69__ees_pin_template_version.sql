DO $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM ees_period_templates p
        LEFT JOIN template_version v ON v.template_version_id = p.template_version_id
        WHERE v.template_version_id IS NULL OR v.form_template_id IS DISTINCT FROM p.form_template_id
    ) THEN
        RAISE EXCEPTION 'An EES period points to a missing or inconsistent template version.';
    END IF;
END $$;

ALTER TABLE ees_period_templates
    ADD CONSTRAINT fk_ees_period_template_version
    FOREIGN KEY (template_version_id) REFERENCES template_version (template_version_id);
CREATE INDEX idx_ees_period_template_version ON ees_period_templates (template_version_id);
ALTER TABLE ees_period_templates DROP COLUMN form_template_id;
