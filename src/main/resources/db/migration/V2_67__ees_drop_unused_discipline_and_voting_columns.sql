ALTER TABLE ees_discipline_records DROP COLUMN IF EXISTS issued_by;
ALTER TABLE ees_vote_participations DROP COLUMN IF EXISTS voter_name;
DROP INDEX IF EXISTS idx_personal_eval_party_cell;
