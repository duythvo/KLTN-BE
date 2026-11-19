-- Unit (faculty) votes opened from the QR screen: scoped to a department and closed at expires_at.
ALTER TABLE ees_vote_sessions ADD COLUMN IF NOT EXISTS department_id VARCHAR(36);
ALTER TABLE ees_vote_sessions ADD COLUMN IF NOT EXISTS expires_at TIMESTAMP;
