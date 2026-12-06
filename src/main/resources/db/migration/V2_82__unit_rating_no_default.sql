-- Mức xếp loại đơn vị do Trưởng khoa tự chọn: phiếu đơn vị tự tạo khi mở trang không còn mặc định "Hoàn thành tốt nhiệm vụ".
-- Phiếu đã có mức giữ nguyên.
ALTER TABLE ees_unit_evaluations ALTER COLUMN proposed_rating DROP DEFAULT;
ALTER TABLE ees_unit_evaluations ALTER COLUMN proposed_rating DROP NOT NULL;
