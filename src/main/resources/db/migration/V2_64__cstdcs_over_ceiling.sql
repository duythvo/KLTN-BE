-- 2026-11-29: Trưởng khoa đề nghị CSTĐCS vượt trần 15% (người > 50% phiếu nhưng ngoài suất), bắt buộc lý do; không giới hạn số người.
ALTER TABLE ees_vote_candidates ADD COLUMN IF NOT EXISTS over_ceiling BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE ees_vote_candidates ADD COLUMN IF NOT EXISTS over_ceiling_reason TEXT;
