-- Run with psql -v ON_ERROR_STOP=1 -v upgrade=true (or false) against a disposable database.
BEGIN;
CREATE SCHEMA ees_phase17_smoke;
SET LOCAL search_path TO ees_phase17_smoke;

CREATE TABLE ees_achievement_history (
    id varchar(255) PRIMARY KEY, user_id varchar(255), kind text, academic_year text,
    content text, decision_number text, created_at timestamptz, updated_at timestamptz,
    subject_type text, source text, status text, code text
);
CREATE TABLE ees_discipline_records (issued_by text);
CREATE TABLE ees_vote_participations (voter_name text, voter_id text);
CREATE TABLE template_version (template_version_id text PRIMARY KEY, form_template_id text);
CREATE TABLE ees_period_templates (
    id varchar(36) PRIMARY KEY, period_id text, form_code text, form_template_id text, template_version_id text NOT NULL,
    created_at timestamp NOT NULL DEFAULT now(), UNIQUE (period_id, form_code)
);
CREATE TABLE ees_personal_evaluations (
    id varchar(36) PRIMARY KEY, period_id text, form_type text, criteria_scores_json jsonb, cstdcs_report_json jsonb,
    extra_values_json text, strengths text, weaknesses text, remedies text, approved_by text, approved_at timestamp,
    created_at timestamp DEFAULT now(), updated_at timestamp, created_by text, updated_by text
);
CREATE TABLE ees_emulation_dossiers (
    id varchar(36) PRIMARY KEY, period_id text, extra_values_json text, collective_report_json text,
    created_at timestamp DEFAULT now(), updated_at timestamp, created_by text, updated_by text
);
CREATE TABLE ees_unit_evaluations (
    id varchar(36) PRIMARY KEY, period_id text, criteria_scores_json text, meeting_minutes_summary text,
    created_at timestamp DEFAULT now(), updated_at timestamp, created_by text, updated_by text
);
CREATE TABLE ees_vote_sessions (id varchar(36) PRIMARY KEY, mode text);
CREATE TABLE users (personal_id text, full_name text);
CREATE TABLE ees_supplement_values (
    id varchar(36) PRIMARY KEY, period_id text, template_id text, owner_type text, owner_id text,
    values_json text, updated_at timestamp, updated_by text
);

\if :upgrade
\ir ../src/main/resources/db/migration/V2_14__personal_history.sql
INSERT INTO ees_achievement_history VALUES (
    'verified', 'u', 'TITLE', '2025-2026', 'CSTĐCS', '1', now(), now(),
    'PERSON', 'SELF_DECLARED', 'VERIFIED', 'CHIEN_SI_THI_DUA_CO_SO'
);
INSERT INTO ees_personal_history VALUES
    ('verified', 'u', 'TITLE', '2025-2026', 'CSTĐCS', '1', now(), now()),
    ('legacy', 'u', 'TITLE', '2024-2025', 'CSTĐCS', '2', now(), now());
INSERT INTO template_version VALUES ('version', 'template');
INSERT INTO ees_period_templates (id, period_id, form_code, form_template_id, template_version_id)
VALUES ('form', 'period', 'BO_SUNG:template', 'template', 'version');
INSERT INTO ees_personal_evaluations (id, period_id, form_type, criteria_scores_json, cstdcs_report_json,
                                     extra_values_json, strengths, approved_by, approved_at)
VALUES ('person', 'period', 'MAU_01_VIEN_CHUC', '{"zero":0}', '{"new":false}', '{"field":[""]}', 'test', 'reviewer', now());
INSERT INTO ees_emulation_dossiers (id, period_id, extra_values_json, collective_report_json)
VALUES ('unit', 'period', '{"MAU_4_TAP_THE_LDTT":{"extraKey":0},"unknown":{"keep":true}}', 'legacy non-JSON report');
INSERT INTO ees_unit_evaluations (id, period_id, criteria_scores_json, meeting_minutes_summary)
VALUES ('scores', 'period', '{"criterion":0}', 'legacy minutes');
INSERT INTO ees_vote_sessions VALUES ('vote', 'ELECTRONIC');
INSERT INTO users VALUES ('reviewer', 'Reviewer');
INSERT INTO ees_vote_participations VALUES ('Voter Name', 'person');
INSERT INTO ees_supplement_values VALUES
    ('person-record', 'period', 'template', 'PERSON', 'person', '{"count":0}', now(), 'editor'),
    ('unit-record', 'period', 'template', 'UNIT', 'unit', '{"ok":false}', now(), 'editor');
\endif

\ir ../src/main/resources/db/migration/V2_22__evaluation_action_log.sql
\ir ../src/main/resources/db/migration/V2_66__ees_merge_legacy_personal_history.sql
\ir ../src/main/resources/db/migration/V2_67__ees_drop_unused_discipline_and_voting_columns.sql
\ir ../src/main/resources/db/migration/V2_68__ees_drop_merged_personal_history.sql
\ir ../src/main/resources/db/migration/V2_69__ees_pin_template_version.sql
\ir ../src/main/resources/db/migration/V2_70__ees_form_submissions.sql
\ir ../src/main/resources/db/migration/V2_71__ees_drop_migrated_supplements.sql

DO $$
BEGIN
    IF to_regclass('ees_personal_history') IS NOT NULL OR to_regclass('ees_supplement_values') IS NOT NULL THEN
        RAISE EXCEPTION 'Legacy tables were not removed';
    END IF;
    IF EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = current_schema() AND column_name IN ('issued_by', 'voter_name')
    ) THEN
        RAISE EXCEPTION 'Unused columns were not removed';
    END IF;
END $$;

\if :upgrade
DO $$
BEGIN
    IF (SELECT count(*) FROM ees_achievement_history) <> 2
       OR NOT EXISTS (SELECT 1 FROM ees_achievement_history WHERE id = 'verified' AND status = 'VERIFIED')
       OR NOT EXISTS (SELECT 1 FROM ees_achievement_history WHERE id = 'legacy' AND status = 'PENDING'
                      AND code = 'CHIEN_SI_THI_DUA_CO_SO') THEN
        RAISE EXCEPTION 'Legacy history merge did not preserve and classify its records';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM ees_form_submissions WHERE id = 'person-record'
                   AND personal_evaluation_id = 'person' AND values_json = '{"count":0}'::jsonb)
       OR NOT EXISTS (SELECT 1 FROM ees_form_submissions WHERE id = 'unit-record'
                      AND dossier_id = 'unit' AND values_json = '{"ok":false}'::jsonb)
       OR NOT EXISTS (SELECT 1 FROM ees_vote_participations WHERE voter_id = 'person') THEN
        RAISE EXCEPTION 'Supplement or voter data was lost';
    END IF;
END $$;

INSERT INTO ees_form_submissions (id, form_id, personal_evaluation_id, values_json)
VALUES ('replacement', 'form', 'person', '{"count":1}')
ON CONFLICT ON CONSTRAINT uk_ees_form_submission_owner DO UPDATE
    SET values_json = EXCLUDED.values_json;

DO $$
BEGIN
    IF (SELECT count(*) FROM ees_form_submissions) <> 2
       OR NOT EXISTS (SELECT 1 FROM ees_form_submissions WHERE id = 'person-record'
                      AND values_json = '{"count":1}'::jsonb) THEN
        RAISE EXCEPTION 'Saving an existing form submission did not preserve its identity';
    END IF;
END $$;
\endif

\ir ../src/main/resources/db/migration/V2_72__ees_move_main_form_values.sql
\ir ../src/main/resources/db/migration/V2_73__ees_move_legacy_approval_actor.sql

\if :upgrade
DO $$
BEGIN
    IF (SELECT count(*) FROM ees_form_submissions) <> 8 THEN
        RAISE EXCEPTION 'Main form migration produced the wrong number of rows';
    END IF;
    IF NOT EXISTS (SELECT 1 FROM ees_form_submissions s JOIN ees_period_templates f ON s.form_id = f.id
                   WHERE f.form_code = 'MAU_01' AND f.template_version_id IS NULL
                     AND s.personal_evaluation_id = 'person' AND s.values_json->'criteria' = '{"zero":0}'::jsonb)
       OR NOT EXISTS (SELECT 1 FROM ees_form_submissions s JOIN ees_period_templates f ON s.form_id = f.id
                      WHERE f.form_code = 'MAU_06_CSTDCS' AND s.values_json->'report' = '{"new":false}'::jsonb)
       OR NOT EXISTS (SELECT 1 FROM ees_form_submissions s JOIN ees_period_templates f ON s.form_id = f.id
                      WHERE f.form_code = 'COLLECTIVE_REPORT' AND s.values_json->>'report' = 'legacy non-JSON report')
       OR NOT EXISTS (SELECT 1 FROM ees_form_submissions s JOIN ees_period_templates f ON s.form_id = f.id
                      WHERE f.form_code = 'DOSSIER_EXTRA' AND s.values_json->'extra' = '{"unknown":{"keep":true}}'::jsonb)
       OR NOT EXISTS (SELECT 1 FROM ees_form_submissions
                      WHERE unit_evaluation_id = 'scores' AND values_json->'criteria' = '{"criterion":0}'::jsonb
                        AND values_json->>'legacyMeetingSummary' = 'legacy minutes')
       OR NOT EXISTS (SELECT 1 FROM ees_evaluation_action_logs
                      WHERE evaluation_id = 'person' AND actor_personal_id = 'reviewer' AND action = 'APPROVED') THEN
        RAISE EXCEPTION 'Main form migration did not preserve report, scores or extra values';
    END IF;
END $$;
\endif

ROLLBACK;
