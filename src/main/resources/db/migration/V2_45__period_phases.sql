-- deploy_v6: tên / mô tả từng giai đoạn của đợt (thẻ giai đoạn khi tạo đợt). Ngày giai đoạn vẫn là các mốc sẵn có:
-- GĐ1 start_date → personal_deadline, GĐ2 → review_deadline, GĐ3 → unit_deadline.
ALTER TABLE ees_evaluation_periods ADD COLUMN IF NOT EXISTS phases_json TEXT;
