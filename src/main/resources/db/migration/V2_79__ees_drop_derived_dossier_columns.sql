-- 2026-11-30 PHASE-18 bước D: hồ sơ khoa bỏ cột tính ra được.
-- proposal_date = ngày nộp (đọc từ submitted_at, PHASE-16 F); meeting_date / attendee_count / absent_count:
-- giao diện lấy từ vòng 1 bỏ phiếu bình xét của khoa (ngày đóng vòng, số người bỏ phiếu; vắng = thành viên − số dự).
ALTER TABLE ees_emulation_dossiers DROP COLUMN IF EXISTS proposal_date;
ALTER TABLE ees_emulation_dossiers DROP COLUMN IF EXISTS meeting_date;
ALTER TABLE ees_emulation_dossiers DROP COLUMN IF EXISTS attendee_count;
ALTER TABLE ees_emulation_dossiers DROP COLUMN IF EXISTS absent_count;
