-- PHASE-15 ①a: đánh giá của Nhà trường trên Mẫu 01/02 mục IV + đánh dấu đã xem hồ sơ
ALTER TABLE ees_personal_evaluations ADD COLUMN IF NOT EXISTS school_rating VARCHAR(40);
ALTER TABLE ees_personal_evaluations ADD COLUMN IF NOT EXISTS school_comment TEXT;
ALTER TABLE ees_personal_evaluations ADD COLUMN IF NOT EXISTS school_rating_note TEXT;
ALTER TABLE ees_personal_evaluations ADD COLUMN IF NOT EXISTS school_reviewed BOOLEAN NOT NULL DEFAULT FALSE;
