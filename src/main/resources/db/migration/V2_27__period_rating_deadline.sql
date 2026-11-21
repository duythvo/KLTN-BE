-- PHASE-11: hạn nạp điểm tháng (giai đoạn Chuẩn bị, trước ngày bắt đầu đợt)
ALTER TABLE ees_evaluation_periods ADD COLUMN IF NOT EXISTS rating_deadline TIMESTAMP;
