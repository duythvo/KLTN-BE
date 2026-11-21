-- PHASE-14: nhận xét của lãnh đạo trực tiếp (Mẫu 01/02 mục III.2) — Trưởng khoa nhận xét hàng loạt sau khi họp xong
ALTER TABLE ees_personal_evaluations ADD COLUMN IF NOT EXISTS leader_comment TEXT;
