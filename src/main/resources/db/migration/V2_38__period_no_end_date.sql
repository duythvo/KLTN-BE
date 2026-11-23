-- Đợt không còn ngày kết thúc: kết thúc khi Hội đồng Trường ban hành quyết định khen thưởng.
ALTER TABLE ees_evaluation_periods ALTER COLUMN end_date DROP NOT NULL;
