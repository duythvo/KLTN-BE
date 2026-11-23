-- PHASE-16 C: kỷ luật nạp cùng file điểm tháng.
-- Lô thư ký: kỷ luật gắn vào ô điểm của tháng kỷ luật, chỉ ghi vào ees_discipline_records khi TC-HC ban hành.
ALTER TABLE ees_monthly_rating_batch_items ADD COLUMN IF NOT EXISTS discipline_level VARCHAR(20);
ALTER TABLE ees_monthly_rating_batch_items ADD COLUMN IF NOT EXISTS discipline_decision VARCHAR(100);
-- Nguồn bản ghi kỷ luật: MONTHLY_IMPORT (nạp cùng điểm tháng, ghi đè theo người + đợt); null = nhập khác.
ALTER TABLE ees_discipline_records ADD COLUMN IF NOT EXISTS source VARCHAR(30);
ALTER TABLE ees_discipline_records ADD COLUMN IF NOT EXISTS period_id VARCHAR(255);
CREATE INDEX IF NOT EXISTS idx_discipline_period_source ON ees_discipline_records (period_id, source);
