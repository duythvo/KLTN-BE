-- Hồ sơ mới để trống biểu mẫu: người kê khai tự chọn Mẫu 01 / Mẫu 02 (bắt buộc khi nộp).
ALTER TABLE ees_personal_evaluations ALTER COLUMN form_type DROP NOT NULL;
