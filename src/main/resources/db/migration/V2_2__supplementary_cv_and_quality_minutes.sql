-- ==============================================================================
-- Migration V2_2: Bổ sung lý lịch linh hoạt & Tách biệt 3 file scan minh chứng Bước 3
-- 1. Cho phép evaluation_id trong ees_personal_cvs có thể NULL (để kê khai lý lịch độc lập)
-- 2. Thêm cột scanned_quality_minutes_url trong ees_emulation_dossiers (Biên bản họp Mẫu 08)
-- ==============================================================================

ALTER TABLE ees_personal_cvs ALTER COLUMN evaluation_id DROP NOT NULL;

ALTER TABLE ees_emulation_dossiers 
ADD COLUMN IF NOT EXISTS scanned_quality_minutes_url VARCHAR(512);

