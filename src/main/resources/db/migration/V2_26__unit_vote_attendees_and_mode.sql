-- Bước 2 (PHASE-10): tỷ lệ biểu quyết tính trên số người dự họp (S2-D2); họp trực tiếp nhập tay kết quả phiếu giấy (S2-D3).
ALTER TABLE ees_vote_sessions ADD COLUMN IF NOT EXISTS attendee_count INTEGER;
ALTER TABLE ees_vote_sessions ADD COLUMN IF NOT EXISTS mode VARCHAR(20);
