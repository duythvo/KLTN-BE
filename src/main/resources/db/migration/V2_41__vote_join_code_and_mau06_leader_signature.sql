-- Phòng bỏ phiếu đơn vị: mã của từng vòng (QR chiếu tại cuộc họp) — chỉ người có mã mới bỏ phiếu được.
ALTER TABLE ees_vote_sessions ADD COLUMN IF NOT EXISTS join_code VARCHAR(16);
-- Mẫu 6: chữ ký Trưởng đơn vị chép vào hồ sơ người được bầu CSTĐCS khi hoàn thành họp.
ALTER TABLE ees_personal_evaluations ADD COLUMN IF NOT EXISTS leader_signature_url TEXT;
ALTER TABLE ees_personal_evaluations ADD COLUMN IF NOT EXISTS leader_signer_name VARCHAR(255);
