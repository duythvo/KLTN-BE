-- 2026-11-30 PHASE-18 bước C: bỏ luồng Phòng TC-HC duyệt điểm tháng — đơn vị gửi là ban hành; TC-HC nạp cả trường ban hành ngay.
-- Lô cũ đang chờ duyệt về lại nháp (đơn vị gửi lại để ban hành); lô bị trả lại coi như đã thay thế.
UPDATE ees_monthly_rating_batches SET status = 'DRAFT' WHERE status = 'SUBMITTED';
UPDATE ees_monthly_rating_batches SET status = 'WITHDRAWN' WHERE status = 'REJECTED';
ALTER TABLE ees_monthly_rating_batches DROP COLUMN IF EXISTS reviewed_by;
ALTER TABLE ees_monthly_rating_batches DROP COLUMN IF EXISTS reviewed_at;
ALTER TABLE ees_monthly_rating_batches DROP COLUMN IF EXISTS reject_reason;
-- Hạn nạp điểm tháng chỉ còn dùng cho đường TC-HC xử lý lô quá hạn (đã bỏ)
ALTER TABLE ees_evaluation_periods DROP COLUMN IF EXISTS rating_deadline;
