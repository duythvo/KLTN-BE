-- PHASE-15 ④: Chủ tịch Hội đồng trường ký trong hệ thống (chữ ký Profile) — dùng cho QĐ, mục IV Mẫu 01/02, phần BGH Mẫu 07
ALTER TABLE ees_emulation_decisions ADD COLUMN IF NOT EXISTS signer_id VARCHAR(36);
ALTER TABLE ees_emulation_decisions ADD COLUMN IF NOT EXISTS signature TEXT;
