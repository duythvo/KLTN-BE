-- PHASE-14: Công văn hướng dẫn tổng kết thi đua của Trường (TC-HC nhập khi tạo đợt) — in vào Tờ trình (Mẫu 1)
ALTER TABLE ees_evaluation_periods ADD COLUMN IF NOT EXISTS guidance_doc_number VARCHAR(64);
ALTER TABLE ees_evaluation_periods ADD COLUMN IF NOT EXISTS guidance_doc_date TIMESTAMP;
