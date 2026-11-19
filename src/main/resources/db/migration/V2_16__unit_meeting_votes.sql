-- Unit meeting: round 1 (agree with self rating) and round 2 (elect CSTĐCS).
ALTER TABLE ees_vote_sessions ADD COLUMN IF NOT EXISTS kind VARCHAR(30);
ALTER TABLE ees_vote_candidates ADD COLUMN IF NOT EXISTS evaluation_id VARCHAR(36);
ALTER TABLE ees_vote_candidates ADD COLUMN IF NOT EXISTS rating VARCHAR(50);
ALTER TABLE ees_personal_evaluations ADD COLUMN IF NOT EXISTS unit_rating VARCHAR(50);
ALTER TABLE ees_personal_evaluations ADD COLUMN IF NOT EXISTS unit_rating_note TEXT;
