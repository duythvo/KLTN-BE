-- ==============================================================================
-- Migration V2_4: Thêm trường hire_date vào bảng users phục vụ tính thâm niên & số tháng công tác
-- ==============================================================================

ALTER TABLE users
ADD COLUMN IF NOT EXISTS hire_date DATE;

