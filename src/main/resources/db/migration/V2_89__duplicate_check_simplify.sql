-- 2026-12-13: AI rút gọn (docs/PLAN-AI-KIEM-TRA-TRUNG-DON-GIAN.md) — AI chỉ tìm 3 sáng kiến giống nhất, không xếp mức,
-- không gửi thông báo. Kết quả cũ (result_json có level/score) được thay ở lần kiểm tra / đồng bộ kế tiếp.
DROP INDEX IF EXISTS idx_innovation_duplicate_checks_level;
ALTER TABLE innovation_duplicate_checks DROP COLUMN IF EXISTS level;
DELETE FROM ees_notifications WHERE type = 'DUPLICATE_SUSPECTED';
