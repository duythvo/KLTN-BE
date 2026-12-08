-- 2026-12-08 (Phase 19): ngày nộp sáng kiến — AI kiểm tra trùng một chiều theo thứ tự nộp (nộp sau so với nộp trước).
ALTER TABLE innovations ADD COLUMN IF NOT EXISTS submitted_at TIMESTAMP;
-- dữ liệu cũ chưa lưu ngày nộp: lấy ngày tạo (gần đúng)
UPDATE innovations SET submitted_at = created_at WHERE submitted_at IS NULL AND status <> 'DRAFT';
