-- Additive migration; historical rows with NULL engine_version continue to resolve to v1.
ALTER TABLE template_version ADD COLUMN IF NOT EXISTS engine_version varchar(255);
ALTER TABLE template_version ADD COLUMN IF NOT EXISTS schema_version integer;
ALTER TABLE template_version ADD COLUMN IF NOT EXISTS original_file_path varchar(255);
ALTER TABLE template_version ADD COLUMN IF NOT EXISTS compiled_file_path varchar(255);
ALTER TABLE template_version ADD COLUMN IF NOT EXISTS original_sha256 varchar(64);
ALTER TABLE template_version ADD COLUMN IF NOT EXISTS compiled_sha256 varchar(64);
ALTER TABLE template_version ADD COLUMN IF NOT EXISTS fields_v2_json jsonb;
ALTER TABLE generated_documents ADD COLUMN IF NOT EXISTS template_version_id varchar(255);
ALTER TABLE generated_documents ADD COLUMN IF NOT EXISTS input_values_json jsonb;
ALTER TABLE template_version ADD COLUMN IF NOT EXISTS archived boolean;
ALTER TABLE template_version ADD COLUMN IF NOT EXISTS migration_report_json jsonb;
