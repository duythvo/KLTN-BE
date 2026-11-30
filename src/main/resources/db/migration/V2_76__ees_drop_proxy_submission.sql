-- 2026-11-30 PHASE-18 bước E: ngừng hẳn nghiệp vụ nộp hộ (trang đã ẩn từ PHASE-16).
-- Bản scan chữ ký nộp hộ cũ (nếu có) vẫn nằm trên MinIO ở evaluations/<đợt>/proxy-signatures/.
ALTER TABLE ees_personal_evaluations DROP COLUMN IF EXISTS is_proxy;
ALTER TABLE ees_personal_evaluations DROP COLUMN IF EXISTS proxy_user_id;
ALTER TABLE ees_personal_evaluations DROP COLUMN IF EXISTS proxy_signature_scan_url;
