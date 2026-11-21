-- PHASE-09: Mốc "Hạn duyệt hồ sơ" (chốt danh sách bình xét) và bước Trưởng đơn vị duyệt hồ sơ cá nhân.
-- GĐ2 (chi bộ nhận xét + đơn vị duyệt) kết thúc tại review_deadline; sau mốc này danh sách bình xét bị chốt.
ALTER TABLE ees_evaluation_periods ADD COLUMN IF NOT EXISTS review_deadline TIMESTAMP;

-- Đợt cũ chưa có mốc: lấy điểm giữa hạn cá nhân và hạn đơn vị.
UPDATE ees_evaluation_periods
SET review_deadline = personal_deadline + (unit_deadline - personal_deadline) / 2
WHERE review_deadline IS NULL AND personal_deadline IS NOT NULL AND unit_deadline IS NOT NULL;

-- Trạng thái mới UNIT_APPROVED (đã duyệt, vào danh sách bình xét) — cột status là VARCHAR(30), không có CHECK.
ALTER TABLE ees_personal_evaluations ADD COLUMN IF NOT EXISTS approved_at TIMESTAMP;
ALTER TABLE ees_personal_evaluations ADD COLUMN IF NOT EXISTS approved_by VARCHAR(255);
