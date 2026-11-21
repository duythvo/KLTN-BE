-- PHASE-09 (2026-11-20): trưởng đơn vị, đối tượng phải đánh giá, khóa chống ghi đè đồng thời, một đợt mở.

-- Trưởng đơn vị (mỗi đơn vị 1 người): người duy nhất được tự rà soát và duyệt hồ sơ của chính mình
ALTER TABLE departments ADD COLUMN IF NOT EXISTS head_user_id VARCHAR(255);

-- Thuộc diện đánh giá: mọi viên chức / người lao động = TRUE; tài khoản hệ thống = FALSE
ALTER TABLE users ADD COLUMN IF NOT EXISTS is_evaluation_subject BOOLEAN NOT NULL DEFAULT TRUE;
UPDATE users SET is_evaluation_subject = FALSE WHERE personal_id IN ('admin', 'superadmin', '00000001');

-- Khóa lạc quan: chặn ghi đè khi hai người cùng thao tác một hồ sơ (vd duyệt và nhận xét chi bộ cùng lúc)
ALTER TABLE ees_personal_evaluations ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

-- Chỉ một đợt đánh giá ở trạng thái OPEN (chỉ tạo chỉ mục khi dữ liệu hiện tại thỏa; ứng dụng cũng kiểm tra)
DO $$
BEGIN
  IF (SELECT COUNT(*) FROM ees_evaluation_periods WHERE status = 'OPEN') <= 1 THEN
    CREATE UNIQUE INDEX IF NOT EXISTS uq_ees_single_open_period ON ees_evaluation_periods (status) WHERE status = 'OPEN';
  END IF;
END $$;
