-- PHASE-14: hồ sơ đơn vị tự điền + chữ ký từ Profile (thư ký cuộc họp ký biên bản, trưởng đơn vị ký khi nộp)
ALTER TABLE ees_emulation_dossiers ADD COLUMN IF NOT EXISTS meeting_secretary_id VARCHAR(36);
ALTER TABLE ees_emulation_dossiers ADD COLUMN IF NOT EXISTS minutes_sign_requested BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE ees_emulation_dossiers ADD COLUMN IF NOT EXISTS secretary_signature TEXT;
ALTER TABLE ees_emulation_dossiers ADD COLUMN IF NOT EXISTS secretary_signed_at TIMESTAMP;
ALTER TABLE ees_emulation_dossiers ADD COLUMN IF NOT EXISTS secretary_signed_fingerprint VARCHAR(512);
ALTER TABLE ees_emulation_dossiers ADD COLUMN IF NOT EXISTS secretary_reject_reason TEXT;
ALTER TABLE ees_emulation_dossiers ADD COLUMN IF NOT EXISTS leader_signature TEXT;
