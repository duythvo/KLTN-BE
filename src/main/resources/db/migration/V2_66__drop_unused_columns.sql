-- Drop columns no code reads: the old secretary-signing flow (replaced by template_sign_requests/steps)
-- and write-only fields nothing ever displays or queries.
ALTER TABLE ees_emulation_dossiers
    DROP COLUMN IF EXISTS minutes_sign_requested,
    DROP COLUMN IF EXISTS secretary_signature,
    DROP COLUMN IF EXISTS secretary_signed_at,
    DROP COLUMN IF EXISTS secretary_signed_fingerprint,
    DROP COLUMN IF EXISTS secretary_reject_reason;
ALTER TABLE template_version DROP COLUMN IF EXISTS migration_report_json;
ALTER TABLE attachments DROP COLUMN IF EXISTS created_by, DROP COLUMN IF EXISTS update_by;
ALTER TABLE ees_discipline_records DROP COLUMN IF EXISTS issued_by;
ALTER TABLE ees_emulation_decisions DROP COLUMN IF EXISTS signer_id;
ALTER TABLE generated_documents DROP COLUMN IF EXISTS original_template_name, DROP COLUMN IF EXISTS file_size;
ALTER TABLE ees_personal_evaluations DROP COLUMN IF EXISTS approved_by;
ALTER TABLE ees_vote_participations DROP COLUMN IF EXISTS voter_name;
