-- Bình xét online (2026-11-25): Trưởng khoa đặt lịch 3 vòng bỏ phiếu (vòng 3 tuỳ chọn); hệ thống tự mở / đóng theo lịch.
ALTER TABLE ees_emulation_dossiers ADD COLUMN IF NOT EXISTS vote_schedule_json TEXT;
