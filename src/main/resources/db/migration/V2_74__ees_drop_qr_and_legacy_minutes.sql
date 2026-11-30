-- 2026-11-30 PHASE-17: bỏ mã phòng bỏ phiếu QR (không còn tạo / gửi), số biên bản + 3 file scan biên bản cũ (không còn nơi nhập),
-- ghi chú Hội đồng trường (chỉ lặp lại trạng thái hồ sơ, không ai đọc).
ALTER TABLE ees_vote_sessions DROP COLUMN IF EXISTS join_code;
ALTER TABLE ees_emulation_dossiers DROP COLUMN IF EXISTS meeting_minutes_number;
ALTER TABLE ees_emulation_dossiers DROP COLUMN IF EXISTS scanned_individual_minutes_url;
ALTER TABLE ees_emulation_dossiers DROP COLUMN IF EXISTS scanned_quality_minutes_url;
ALTER TABLE ees_emulation_dossiers DROP COLUMN IF EXISTS scanned_minutes_url;
ALTER TABLE ees_emulation_dossiers DROP COLUMN IF EXISTS council_note;
